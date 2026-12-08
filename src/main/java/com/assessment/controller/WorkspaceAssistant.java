package com.assessment.controller;

import com.assessment.service.AccessScope;
import com.assessment.service.GroqClient;
import com.assessment.service.PracticePack;
import com.assessment.service.PracticePdf;
import com.assessment.service.PublicAiBudget;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import com.assessment.service.WorkspaceService;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
public class WorkspaceAssistant {
    private static final int MAX_QUESTION = 500;
    private final WorkspaceService workspaces;
    private final GroqClient groq;
    private static final String PACKS = WorkspaceAssistant.class.getName() + ".packs";
    private static final String HISTORY = WorkspaceAssistant.class.getName() + ".history";
    private static final String DEFAULT_PACK = "Create a grade 8 Bangla general science practice set with five questions and five distinct student scripts in shuffled question order.";
    private static final List<String> STUDENT_PROFILES = List.of(
        "Full-credit reasoning with a clear cause or justification",
        "Partial credit, using a short everyday explanation that leaves out one key detail",
        "Mostly correct, explaining the answer through a concrete example when applicable",
        "Developing understanding, with a plausible error in the first answer",
        "Concise reasoning that explains an effect or gives a practical application when applicable"
    );
    private final boolean publicDemo;
    private final boolean publicAiEnabled;
    private final PublicAiBudget publicBudget = new PublicAiBudget();
    private final Semaphore providerRequests = new Semaphore(2);
    private final Semaphore pdfRequests = new Semaphore(2);

    public WorkspaceAssistant(WorkspaceService workspaces, GroqClient groq, Environment environment) {
        this.workspaces = workspaces;
        this.groq = groq;
        this.publicDemo = environment.acceptsProfiles(Profiles.of("public-demo"));
        this.publicAiEnabled = environment.getProperty("ASSESSMENT_PUBLIC_ASSISTANT_ENABLED", Boolean.class, false);
    }

    public record Request(String topic, String question, String previousQuestion, String scriptId,
        Integer questionCount, Integer studentCount) {}
    public record Link(String label, String href) {}
    public record Reply(String answer, String source, List<Link> links) {}

    @PostMapping("/api/assistant")
    public ResponseEntity<Reply> respond(@RequestBody Request request, HttpServletRequest http) {
        if (tooLong(request.question()) || tooLong(request.previousQuestion()) ||
            (request.scriptId() != null && !request.scriptId().matches("[A-Za-z0-9_-]{1,80}"))) {
            throw DocumentApi.invalid("Use up to 500 characters per question and a valid script reference.");
        }
        String role = AccessScope.role();
        var guide = publicDemo ? new Reply("Open a sample as Marker and use exact excerpts from its reference transcription to support your marks. After submitting, switch to Moderator to approve it and download the mark sheet.", "Guide",
            List.of(new Link("Answer scripts", "/scripts"), new Link("Switch demo role", "/profile"))) : guide(role);
        String topic = Objects.toString(request.topic(), "");
        Reply reply = switch (topic) {
            case "next" -> next(role);
            case "ocr" -> publicDemo ? new Reply("The demo comes with a reference transcription for each sample. Open OCR Text beside the original page to compare them.", "Guide", List.of(new Link("Public dataset", "/dataset"))) : ocr(request.scriptId(), role);
            case "guide" -> guide;
            case "ask" -> ask(request, role, guide, http, false);
            case "practice" -> ask(request, role, guide, http, true);
            default -> throw DocumentApi.invalid("Choose next, ocr, guide, ask, or practice.");
        };
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(reply);
    }

    private static boolean tooLong(String value) {
        return value != null && value.length() > MAX_QUESTION;
    }

    private Reply next(String role) {
        var workspace = workspaces.readWithoutAudit();
        var scripts = workspace.scripts.stream().filter(AccessScope::visible).toList();
        long ready = scripts.stream().filter(row -> "To Review".equals(row.get("status"))).count();
        long inReview = scripts.stream().filter(row -> "In Review".equals(row.get("status"))).count();
        long moderation = scripts.stream().filter(row -> "Pending Moderation".equals(row.get("status"))).count();
        long appeals = scripts.stream().filter(row -> row.get("activeAppeal") != null ||
            "Appeal Review".equals(row.get("status"))).count();
        return switch (role) {
            case "TEACHER" -> {
                if (publicDemo) yield new Reply(
                    "%d sample scripts · %d to review · %d awaiting moderation.".formatted(scripts.size(), ready, moderation),
                    "Workspace", List.of(new Link("Scripts", "/scripts"), new Link("Public dataset", "/dataset")));
                if (workspace.exams.isEmpty()) yield new Reply("Start by creating an exam, then publish its question rubrics.",
                    "Workspace", List.of(new Link("Create exam", "/exams?create=1")));
                if (scripts.isEmpty()) yield new Reply("No scripts have been uploaded. Check the rubric, then upload a sample.",
                    "Workspace", List.of(new Link("Rubrics", "/rubrics"), new Link("Upload scripts", "/upload")));
                yield new Reply("%d scripts · %d to review · %d awaiting moderation · %d in appeal."
                    .formatted(scripts.size(), ready, moderation, appeals), "Workspace",
                    List.of(new Link("Scripts", "/scripts"), new Link("Reports", "/reports")));
            }
            case "MODERATOR" -> new Reply("%d submissions await moderation. %d scripts have an active appeal."
                .formatted(moderation, appeals), "Workspace",
                List.of(new Link("Moderation queue", "/moderation"), new Link("Reports and appeals", "/reports")));
            default -> new Reply("%d assigned scripts to review · %d in review · %d in appeal."
                .formatted(ready, inReview, appeals), "Workspace", List.of(new Link("Assigned scripts", "/scripts")));
        };
    }

    private Reply ocr(String scriptId, String role) {
        Link scripts = new Link("Find a script", "/scripts");
        if (scriptId == null) return new Reply("Open a script in Review & Assess Answer, then choose OCR status.",
            "Guide", List.of(scripts));
        var workspace = workspaces.readWithoutAudit();
        var script = workspace.scripts.stream().filter(AccessScope::visible)
            .filter(row -> scriptId.equals(row.get("id"))).findFirst();
        if (script.isEmpty()) return new Reply("This script is unavailable in your workspace.", "Workspace", List.of(scripts));
        var job = workspace.jobs.reversed().stream().filter(row -> scriptId.equals(row.get("scriptId"))).findFirst();
        String instruction = "MARKER".equals(role)
            ? "Open Script OCR to inspect extracted pages or run Auto OCR & Assess when the script is editable."
            : "Open the script to inspect the evidence. OCR runs from the assigned Marker account.";
        String summary = job.map(row -> describeJob(row, instruction))
            .orElse("No whole-script OCR job is recorded. " + instruction);
        return new Reply(summary, "Workspace", List.of(new Link("Open review",
            UriComponentsBuilder.fromPath("/review").queryParam("script", scriptId).build().encode().toUriString())));
    }

    private static String describeJob(Map<String, Object> job, String instruction) {
        String status = Objects.toString(job.get("status"), "");
        int progress = job.get("progress") instanceof Number number ? Math.clamp(number.intValue(), 0, 100) : 0;
        return switch (status) {
            case "PENDING" -> "Whole-script OCR is queued. Reopen the review to follow the job.";
            case "RUNNING" -> "Whole-script OCR is processing (%d%%). Reopen the review to follow the job.".formatted(progress);
            case "NEEDS_REVIEW" -> "OCR is ready to verify. Compare each extracted answer with its linked original page.";
            case "MANUAL_REVIEW" -> "OCR needs manual review. Check Script OCR for partial results and inspect the original pages.";
            case "FAILED", "STALE" -> "The OCR result is unavailable or outdated. " + instruction;
            default -> instruction;
        };
    }

    private static Reply guide(String role) {
        return switch (role) {
            case "TEACHER" -> new Reply("""
                1. Create the exam and set the maximum for each question.
                2. Publish a signed rubric. Its criteria must add up to the question maximum.
                3. Upload a PDF or image and choose the matching exam, rubric and reviewers.
                4. Open Reports after moderation to export approved marks or open an appeal.""", "Guide",
                List.of(new Link("Exams", "/exams"), new Link("Rubrics", "/rubrics"), new Link("Upload", "/upload")));
            case "MODERATOR" -> new Reply("""
                1. Open Moderation and inspect the submitted marks and source evidence.
                2. Approve final marks or return the submission with a reason.
                3. Export approved records in Reports. Use Verify to check a signed bundle.
                4. For an appeal, review the revision or uphold the prior decision with a reason.""", "Guide",
                List.of(new Link("Moderation", "/moderation"), new Link("Reports", "/reports"), new Link("Verify", "/verify")));
            default -> new Reply("""
                1. Open an assigned script and run Auto OCR & Assess. Use Run Region OCR for a saved crop.
                2. Compare the draft with the original, correct the transcription and save.
                3. Generate suggestions and check the evidence before saving marks.
                4. Submit all questions for independent moderation.""", "Guide", List.of(new Link("Assigned scripts", "/scripts")));
        };
    }

    private Reply ask(Request request, String role, Reply guide, HttpServletRequest http, boolean explicitPack) {
        String question = Objects.toString(request.question(), explicitPack ? DEFAULT_PACK : "").strip();
        if (question.isBlank()) throw DocumentApi.invalid("Enter a question for the assistant.");
        if (explicitPack && !"TEACHER".equals(role)) return teacherOnly();
        int practiceQuestions = explicitPack ? practiceCount(request.questionCount()) : 5;
        int practiceStudents = explicitPack ? practiceCount(request.studentCount()) : 5;
        if (!groq.assistantEnabled() || (publicDemo && !publicAiEnabled))
            return unavailable("Live AI chat is disabled for this workspace. The workspace shortcuts are available.");
        if (!providerRequests.tryAcquire()) return unavailable("AI chat is busy. Try again in a moment.");

        try {
            String address = http.getRemoteAddr();
            if (publicDemo && !publicBudget.request(address))
                return unavailable("The public demo has reached its chat limit. Try again in a minute.");
            String cleanQuestion = redact(question);
            var session = http.getSession();
            if (explicitPack) return generatePack(cleanQuestion, practiceQuestions, practiceStudents, address, session);

            var context = new LinkedHashMap<String, Object>();
            context.put("role", role);
            context.put("guide", guide.answer());
            context.put("workspaceStatus", next(role).answer());
            if (!publicDemo && request.scriptId() != null) context.put("currentOcrStatus", ocr(request.scriptId(), role).answer());
            var history = conversation(session);
            context.put("recentConversation", history);
            if (history.isEmpty() && request.previousQuestion() != null)
                context.put("previousQuestion", redact(request.previousQuestion()));
            context.put("question", cleanQuestion);

            var result = groq.text("""
                You are a conversational assistant for Bangla Handwritten Answer Assessment Assistant.
                Reply naturally in the language the user is using. For personal questions, describe the
                provided active role and relevant workspace status without making up any personal details.
                Use recentConversation for follow-ups. For workflow questions use the guide and provided
                status, and state what is unknown. Generated exercises are always synthetic. Never claim
                to change records, assign marks, upload work, or create a real exam.
                Return JSON {"action":"answer","answer":"concise plain-text response"}.
                If the user explicitly asks to create Bangla question papers, sample scripts, or a downloadable
                practice pack, select the teacher tool with JSON
                {"action":"practice_pack","questions":5,"students":5,"brief":"short clean topic and grade"}.
                Keep the requested counts from 1 to 5 each, defaulting to 5. General requests for advice or
                a short educational explanation should use action answer. The server checks permissions.
                """, context);
            if ("practice_pack".equals(result.path("action").asText())) {
                if (!"TEACHER".equals(role)) return teacherOnly();
                int questions = boundedCount(result.path("questions"));
                int students = boundedCount(result.path("students"));
                String brief = result.path("brief").asText(cleanQuestion);
                if (brief.length() > MAX_QUESTION) brief = brief.substring(0, MAX_QUESTION);
                return generatePack(redact(brief), questions, students, address, session);
            }
            var answer = result.path("answer");
            if (!answer.isTextual() || answer.asText().isBlank() || answer.asText().length() > 3000)
                return unavailable("Groq returned an incomplete reply. Try again.");
            String response = answer.asText().strip();
            remember(session, cleanQuestion, response);
            return new Reply(response, "Groq AI", List.of());
        } catch (GroqClient.Unavailable ex) {
            return unavailable(ex.retrySeconds() > 0
                ? "Groq is at its current rate limit. Try again shortly."
                : "Groq could not answer right now. Try again shortly.");
        } finally {
            providerRequests.release();
        }
    }

    private Reply generatePack(String prompt, int questions, int students, String address, HttpSession session) {
        if (publicDemo && !publicBudget.pack(address))
            return unavailable("The public demo has reached its practice pack limit. Try again later.");
        String instructions = """
            Write a Bangladesh school practice assessment entirely in natural Bangla. Follow the requested
            subject and grade or use grade 8 general science. Each question is worth 5 marks. The answer key is
            accurate and concise. Create the specified number of distinct fictional student scripts. Each
            student gives exactly one answer to each question, in the SAME canonical question order.
            The studentProfiles array assigns a distinct writing and understanding style to each student
            in order. Apply those differences throughout. Every student's FIRST answer must be visibly
            different in wording and explanation. Never copy the teacher key into a student's answer. Use no
            identities, serial numbers, Markdown, student labels, or answer prefixes inside the text.
            Each student answer should be one or two short sentences, strictly under 240 characters. Prompts
            must be under 160 characters, keys under 300, title under 80. The app shuffles the answers later.
            Return JSON with exactly this structure: {"title":"Bangla title",
              "questions":[{"prompt":"Bangla question","key":"Bangla reference answer"}],
              "students":[["Bangla answer for question 1","Bangla answer for question 2"]]}.
            """;
        var context = Map.of("questionCount", questions, "studentCount", students, "teacherBrief", prompt,
            "studentProfiles", STUDENT_PROFILES.subList(0, students));
        var schema = PracticePack.responseSchema(questions, students);
        var result = groq.structuredText(instructions, context, 7500, schema);
        PracticePack pack;
        try {
            pack = PracticePack.parse(result, questions, students);
        } catch (IllegalArgumentException invalid) {
            var retry = groq.structuredText(instructions + """
                Rewrite the first answer separately for every student. The first student explains the
                correct answer thoroughly, the second gives a partial answer, the third uses an example,
                the fourth makes a believable factual mistake, and the fifth connects it to daily life.
                Match the supplied counts and keep the requested Bangla text short.
                """, context, 7500, schema);
            try {
                pack = PracticePack.parse(retry, questions, students);
            } catch (IllegalArgumentException incomplete) {
                return unavailable("Groq returned an incomplete practice pack. Try again with a short topic and grade.");
            }
        }
        String id = UUID.randomUUID().toString();
        synchronized (session) {
            var packs = packs(session);
            packs.put(id, new OwnedPack(AccessScope.user(), AccessScope.tenant(), pack));
            while (packs.size() > 2) packs.remove(packs.keySet().iterator().next());
            session.setAttribute(PACKS, packs);
        }
        String base = "/api/assistant/packs/" + id + "/";
        var links = new ArrayList<Link>();
        links.add(new Link("Question paper", base + "questions.pdf"));
        links.add(new Link("Teacher answer key", base + "key.pdf"));
        for (int i = 1; i <= students; i++) links.add(new Link("Student " + i + " PDF", base + "student-" + i + ".pdf"));
        links.add(new Link("Download all PDFs and answer map", base + "practice-pack.zip"));
        String answer = pack.title() + "\n\n" + questions + " questions and " + students
            + " synthetic handwriting-style answer scripts are ready. The original question numbers are preserved. "
            + (questions > 1 ? "Answers are shuffled. " : "")
            + "The ZIP includes the teacher key and a JSON answer map.";
        remember(session, prompt, answer);
        return new Reply(answer, "Groq AI", List.copyOf(links));
    }

    @GetMapping("/api/assistant/packs/{id}/{file}")
    public ResponseEntity<byte[]> download(@PathVariable UUID id, @PathVariable String file, HttpServletRequest request)
        throws IOException {
        HttpSession session = request.getSession(false);
        if (session == null) throw missingPack();
        OwnedPack owned;
        synchronized (session) { owned = packs(session).get(id.toString()); }
        if (owned == null || !owned.user().equals(AccessScope.user()) || !owned.tenant().equals(AccessScope.tenant()))
            throw missingPack();
        if (!pdfRequests.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Try downloading again shortly.");
        try {
            var pack = owned.pack();
            byte[] bytes = switch (file) {
                case "questions.pdf" -> PracticePdf.questions(pack, false);
                case "key.pdf" -> PracticePdf.questions(pack, true);
                case "practice-pack.zip" -> PracticePdf.zip(pack);
                default -> {
                    if (!file.matches("student-[1-5]\\.pdf")) throw missingPack();
                    int index = file.charAt(8) - '1';
                    if (index >= pack.students().size()) throw missingPack();
                    yield PracticePdf.student(pack, index);
                }
            };
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(file.endsWith(".zip") ? MediaType.parseMediaType("application/zip") : MediaType.APPLICATION_PDF)
                .header("Content-Disposition", "attachment; filename=\"" + file + "\"").body(bytes);
        } finally {
            pdfRequests.release();
        }
    }

    private record OwnedPack(String user, String tenant, PracticePack pack) {}
    private record Turn(String question, String answer) {}
    private record Conversation(String user, String tenant, List<Turn> turns) {}

    @SuppressWarnings("unchecked")
    private static LinkedHashMap<String, OwnedPack> packs(HttpSession session) {
        Object value = session.getAttribute(PACKS);
        return value instanceof LinkedHashMap<?, ?> existing ? (LinkedHashMap<String, OwnedPack>) existing : new LinkedHashMap<>();
    }

    private static List<Turn> conversation(HttpSession session) {
        Object value = session.getAttribute(HISTORY);
        return value instanceof Conversation history && history.user().equals(AccessScope.user())
            && history.tenant().equals(AccessScope.tenant()) ? history.turns() : List.of();
    }

    private static void remember(HttpSession session, String question, String answer) {
        synchronized (session) {
            var history = new ArrayList<>(conversation(session));
            history.add(new Turn(question, answer.substring(0, Math.min(answer.length(), 1500))));
            if (history.size() > 3) history.removeFirst();
            session.setAttribute(HISTORY, new Conversation(AccessScope.user(), AccessScope.tenant(), List.copyOf(history)));
        }
    }

    private static int practiceCount(Integer count) {
        if (count == null) return 5;
        if (count < 1 || count > 5)
            throw DocumentApi.invalid("Choose between 1 and 5 questions and student scripts.");
        return count;
    }

    private static int boundedCount(JsonNode value) {
        return value.isIntegralNumber() ? Math.clamp(value.asInt(), 1, 5) : 5;
    }

    private static String redact(String input) {
        return input.replaceAll("(?i)\\bgsk_[a-z0-9_-]+", "[credential removed]");
    }

    private static Reply teacherOnly() {
        return new Reply("Practice packs are available in the Teacher role.", "Workspace",
            List.of(new Link("Account and role", "/profile")));
    }

    private static Reply unavailable(String message) { return new Reply(message, "AI unavailable", List.of()); }

    private static ResponseStatusException missingPack() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "This practice pack is unavailable in your session.");
    }
}
