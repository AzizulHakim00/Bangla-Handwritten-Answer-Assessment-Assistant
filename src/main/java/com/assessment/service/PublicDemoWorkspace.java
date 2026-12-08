package com.assessment.service;

import com.assessment.model.Workspace;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;

@Component
@Profile("public-demo")
public class PublicDemoWorkspace {
    private static final String SESSION_KEY = PublicDemoWorkspace.class.getName();
    private static final String TENANT = "_assessment_demo";
    private static final String EXAM = "EX-DEMO-SCIENCE";
    private static final long MAX_REVISION = 31;
    private final ObjectMapper json;
    private final Workspace sample = new Workspace();

    public record Dataset(String title, String source, String license, List<Sample> samples) {}
    public record Sample(String id, String image, String subject, String topic, String question,
                         String transcription, List<Map<String, Object>> rubric) {}

    public PublicDemoWorkspace(ObjectMapper json, DocumentService documents) throws IOException {
        this.json = json.copy().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        Dataset dataset;
        try (var file = new ClassPathResource("static/samples/dataset.json").getInputStream()) {
            dataset = this.json.readValue(file, Dataset.class);
        }
        sample.id = TENANT;
        sample.version = 1L;
        var questions = new ArrayList<Map<String, Object>>();
        var rubrics = new LinkedHashMap<String, List<Map<String, Object>>>();
        for (var entry : dataset.samples()) {
            int question = questions.size() + 1;
            String id = "SCR-" + entry.id();
            var source = documents.path(id);
            try (var image = new ClassPathResource("static" + entry.image()).getInputStream()) {
                Files.copy(image, source, StandardCopyOption.REPLACE_EXISTING);
            }
            var maximum = entry.rubric().stream().map(criterion -> Marks.value(criterion, "marks"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            questions.add(Map.of("question", question, "description", entry.question(), "maximum", maximum));
            rubrics.put(Integer.toString(question), entry.rubric());
            var answer = new LinkedHashMap<String, Object>(Map.of(
                "question", 1, "examQuestion", question, "maximum", maximum, "page", 1,
                "ocr", entry.transcription(), "remarks", "", "criteria", entry.rubric(), "scoringMode", "CRITERIA"));
            var script = new LinkedHashMap<String, Object>(Map.of(
                "id", id, "tenant", TENANT, "exam", EXAM, "candidateToken", entry.id(),
                "marker", "marker@demo.local", "moderator", "moderator@demo.local",
                "mime", "image/png", "pages", 1, "maximum", maximum, "status", "To Review"));
            script.put("answers", List.of(answer));
            script.put("history", List.of());
            script.put("rubricScope", question);
            script.put("size", Files.size(source));
            script.put("sha256", ReportService.hex(Files.readAllBytes(source)));
            script.put("updated", "2026-12-08T00:00:00Z");
            sample.scripts.add(script);
        }
        sample.exams.add(Map.of("id", EXAM, "reference", "DEMO-SCIENCE", "name", "Bangla Science Practice",
            "subject", "General Science", "questions", questions.size(), "date", "2026-12-08",
            "items", questions, "questionRubrics", rubrics));
    }

    Workspace read(String tenant) {
        requireTenant(tenant);
        HttpSession session = session();
        synchronized (WebUtils.getSessionMutex(session)) {
            return copy(current(session));
        }
    }

    Workspace change(String tenant, long expected, Consumer<Workspace> mutation) {
        requireTenant(tenant);
        HttpSession session = session();
        synchronized (WebUtils.getSessionMutex(session)) {
            var workspace = copy(current(session));
            if (workspace.version != expected) throw WorkspaceService.conflict();
            if (workspace.version >= MAX_REVISION)
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Sign out to reset this demo session.");
            mutation.accept(workspace);
            workspace.version++;
            session.setAttribute(SESSION_KEY, workspace);
            return copy(workspace);
        }
    }

    private Workspace current(HttpSession session) {
        return session.getAttribute(SESSION_KEY) instanceof Workspace saved ? saved : sample;
    }

    private Workspace copy(Workspace workspace) { return json.convertValue(workspace, Workspace.class); }

    private static HttpSession session() {
        return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest().getSession();
    }

    private static void requireTenant(String tenant) {
        if (!TENANT.equals(tenant)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Demo workspace not found.");
    }
}
