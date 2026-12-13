package com.assessment.controller;

import com.assessment.config.InstitutionAccounts;
import com.assessment.model.Workspace;
import com.assessment.service.*;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AssessmentJobWorker {
    private static final Logger LOG = LoggerFactory.getLogger(AssessmentJobWorker.class);
    private final WorkspaceService workspaces;
    private final OcrWorker ocr;
    private final InstitutionAccounts accounts;
    private final AiAssessment ai;

    public AssessmentJobWorker(WorkspaceService workspaces, OcrWorker ocr, InstitutionAccounts accounts, AiAssessment ai) {
        this.workspaces = workspaces;
        this.ocr = ocr;
        this.accounts = accounts;
        this.ai = ai;
    }

    @Scheduled(fixedDelay = 2000, initialDelay = 2000)
    public void tick() {
        try {
            for (String tenant : workspaces.tenants()) processNext(workspaces.readWithoutAudit(tenant));
        } catch (Exception ex) {
            if (!(ex instanceof ResponseStatusException))
                LOG.warn("Assessment queue temporarily unavailable ({})", ex.getClass().getSimpleName());
        }
    }

    @SuppressWarnings("unchecked")
    void processNext(Workspace workspace) throws IOException {
        var queued = workspace.jobs.stream().filter(OcrWorker::claimable).findFirst();
        if (queued.isEmpty()) return;
        var job = queued.get();
        String tenant = workspace.id;
        String id = job.get("id").toString(), scriptId = job.get("scriptId").toString();
        var script = WorkspaceService.script(workspace, scriptId);
        boolean vision = !OcrWorker.MODEL.equals(job.get("modelVersion"));
        if (vision && (!ai.enabled() || !ai.version().equals(job.get("modelVersion")))
            || !requestStillAuthorized(tenant, job, script)) {
            workspaces.change(tenant, workspace.version, w -> stale(w, AssessmentJobs.find(w, id)));
            return;
        }
        int pages = ((Number) job.getOrDefault("pageCount", 0)).intValue();
        int pagesDone = ((Number) job.getOrDefault("pagesDone", 0)).intValue();
        if (pagesDone < pages) {
            processPage(workspace, script, job, pagesDone + 1, pages, vision);
            return;
        }
        if (vision && pages > 0 && !job.containsKey("answerGroups") && (Boolean.TRUE.equals(job.get("wholeScriptAnswer"))
                || AssessmentApi.answers(script).stream().anyMatch(answer -> DocumentApi.regions(answer).isEmpty()))) {
            groupPages(workspace, script, job);
            return;
        }
        var inputs = (List<Map<String, Object>>) job.get("inputs");
        var outputs = (List<Map<String, Object>>) job.get("outputs");
        int offset = outputs.size(), attempt = ((Number) job.getOrDefault("stepAttempts", 0)).intValue();
        var input = inputs.get(offset);
        int question = ((Number) input.get("question")).intValue();
        var answer = DocumentApi.answer(script, question);
        if (!AssessmentJobs.matches(job, input, answer)) {
            workspaces.change(tenant, workspace.version, w -> stale(w, AssessmentJobs.find(w, id)));
            return;
        }
        String lease = UUID.randomUUID().toString();
        workspaces.change(tenant, workspace.version, w -> {
            var current = AssessmentJobs.find(w, id);
            current.put("lease", lease);
            current.put("status", "RUNNING");
            current.put("startedAt", Instant.now().toString());
            current.remove("retryAt");
            current.put("attempts", ((Number) current.get("attempts")).intValue() + 1);
            current.put("stepAttempts", attempt + 1);
        });
        var regions = DocumentApi.regions(answer);
        var pagesForScript = ScriptTranscription.pages(script);
        boolean usePageText = regions.isEmpty() || Boolean.TRUE.equals(job.get("wholeScriptAnswer"));
        boolean useLocalRegions = vision && !usePageText && regions.size() > 3;
        Map<String, Object> extracted;
        Map<String, Object> advice = null;
        if (vision) {
            try {
                extracted = usePageText ? ai.groupedAnswer(pagesForScript,
                    (List<?>) job.getOrDefault("answerGroups", List.of()), question)
                    : attempt >= 3 ? manualExtraction()
                    : useLocalRegions ? ocr.recognize(script, regions, job.get("documentSha256"))
                    : ai.readRegions(script, regions, job.get("documentSha256"));
            } catch (GroqClient.Unavailable ex) {
                if (defer(tenant, id, lease, attempt, ex)) return;
                extracted = manualExtraction();
            }
            try {
                advice = ai.suggest(answer, extracted, attempt >= 3);
            } catch (GroqClient.Unavailable ex) {
                if (defer(tenant, id, lease, attempt, ex)) return;
                advice = ai.suggest(answer, extracted, true);
            }
        } else {
            extracted = usePageText ? ScriptTranscription.forAnswer(pagesForScript, AssessmentApi.answers(script), question)
                : attempt >= 3 ? manualExtraction() : ocr.recognize(script, regions, job.get("documentSha256"));
        }
        var completedExtraction = extracted;
        var completedAdvice = advice;
        String scoredText = Objects.toString(answer.get("ocr"), "");
        for (int retry = 0; retry < 5; retry++) {
            var latest = workspaces.readWithoutAudit(tenant);
            try {
                workspaces.change(tenant, latest.version, w -> {
                    var current = AssessmentJobs.find(w, id);
                    if (!lease.equals(current.get("lease"))) return;
                    var latestScript = WorkspaceService.script(w, scriptId);
                    if (!requestStillAuthorized(tenant, current, latestScript)) {
                        stale(w, current);
                        return;
                    }
                    var latestAnswer = DocumentApi.answer(latestScript, question);
                    if (!matches(current, input, latestAnswer)
                        || vision && !scoredText.equals(Objects.toString(latestAnswer.get("ocr"), ""))) {
                        stale(w, current);
                        return;
                    }
                    var extraction = new LinkedHashMap<>(completedExtraction);
                    extraction.put("id", id + "-Q" + question);
                    extraction.put("completedAt", Instant.now().toString());
                    extraction.put("inputSha256", job.get("inputSha256"));
                    extraction.put("modelVersion", vision && !useLocalRegions ? ai.version() : OcrWorker.MODEL);
                    extraction.put("rubricVersion", latestAnswer.getOrDefault("rubricVersion", "legacy"));
                    DocumentApi.preserveOcr(latestAnswer, extraction);
                    if (latestAnswer.get("ocrJob") instanceof Map<?, ?> previous) DocumentApi.preserveOcr(latestAnswer, previous);
                    latestAnswer.put("ocrJob", extraction);
                    var suggestion = vision ? completedAdvice : Suggestions.evaluate(latestAnswer, extraction);
                    latestAnswer.put("suggestion", suggestion);
                    var results = (List<Map<String, Object>>) current.get("outputs");
                    results.add(Map.of("question", question, "answer_id", latestAnswer.getOrDefault("id", "legacy"),
                        "ocr_result_id", extraction.get("id"), "ocr_state", extraction.get("status"),
                        "suggestion_id", suggestion.get("id"), "suggestion_state", suggestion.get("status")));
                    current.put("stepAttempts", 0);
                    current.put("progress", (pages + results.size()) * 100 / (pages + inputs.size()));
                    boolean complete = results.size() == inputs.size();
                    boolean anyReadable = results.stream().anyMatch(row -> "NEEDS_REVIEW".equals(row.get("ocr_state")));
                    current.put("status", complete ? anyReadable ? "NEEDS_REVIEW" : "MANUAL_REVIEW" : "PENDING");
                    if (complete) {
                        current.put("completedAt", Instant.now().toString());
                        w.recordAudit("SYSTEM", "ASSESSMENT_COMPLETED", scriptId, id);
                    }
                });
                return;
            } catch (ResponseStatusException ex) {
                if (ex.getStatusCode().value() != 409) throw ex;
            }
        }
    }

    private void processPage(Workspace workspace, Map<String, Object> script, Map<String, Object> job, int page, int count, boolean vision) {
        String id = job.get("id").toString(), scriptId = script.get("id").toString(), tenant = workspace.id;
        String lease = UUID.randomUUID().toString();
        int attempts = ((Number) job.getOrDefault("stepAttempts", 0)).intValue();
        workspaces.change(tenant, workspace.version, w -> {
            var current = AssessmentJobs.find(w, id);
            current.put("status", "RUNNING");
            current.put("lease", lease);
            current.put("startedAt", Instant.now().toString());
            current.remove("retryAt");
            current.put("stepAttempts", attempts + 1);
            current.put("attempts", ((Number) current.get("attempts")).intValue() + 1);
            if (page == 1) WorkspaceService.script(w, scriptId).remove("automationPages");
        });
        Map<String, Object> result;
        if (vision) {
            try {
                result = attempts >= 3 ? missingPage(page) : ai.readPage(script, page, job.get("documentSha256"));
            } catch (GroqClient.Unavailable ex) {
                if (defer(tenant, id, lease, attempts, ex)) return;
                result = missingPage(page);
            }
        } else {
            result = attempts >= 3 ? Map.of("status", "FAILED", "candidate", "")
                : ocr.recognize(script, List.of(ScriptTranscription.pageRegion(page)), job.get("documentSha256"));
        }
        var completedPage = result;
        for (int retry = 0; retry < 5; retry++) {
            var latest = workspaces.readWithoutAudit(tenant);
            try {
                workspaces.change(tenant, latest.version, w -> {
                    var current = AssessmentJobs.find(w, id);
                    if (!lease.equals(current.get("lease"))) return;
                    var target = WorkspaceService.script(w, scriptId);
                    if (!requestStillAuthorized(tenant, current, target)) {
                        stale(w, current);
                        return;
                    }
                    var extracted = new ArrayList<>(ScriptTranscription.pages(target));
                    var pageResult = new LinkedHashMap<String, Object>(vision ? completedPage : Map.of(
                        "page", page, "text", completedPage.get("candidate"), "status", completedPage.get("status")));
                    if (completedPage.get("sourceSpans") instanceof List<?> spans && !spans.isEmpty()
                        && ((Map<?, ?>) spans.getFirst()).get("ocrConfidence") instanceof Number confidence)
                        pageResult.put("ocrConfidence", confidence);
                    if (!vision && completedPage.get("sourceSpans") instanceof List<?> sources && !sources.isEmpty()
                            && ((Map<?, ?>) sources.getFirst()).get("ocrLines") instanceof List<?> lines)
                        pageResult.put("ocrLines", lines);
                    extracted.add(pageResult);
                    target.put("automationPages", extracted);
                    current.put("pagesDone", page);
                    int questions = AssessmentApi.answers(target).size();
                    current.put("progress", page * 100 / (count + questions));
                    current.put("stepAttempts", 0);
                    current.put("status", "PENDING");
                });
                return;
            } catch (ResponseStatusException ex) {
                if (ex.getStatusCode().value() != 409) throw ex;
            }
        }
    }

    private void groupPages(Workspace workspace, Map<String, Object> script, Map<String, Object> job) {
        String id = job.get("id").toString(), tenant = workspace.id;
        String lease = UUID.randomUUID().toString();
        int attempt = ((Number) job.getOrDefault("stepAttempts", 0)).intValue();
        workspaces.change(tenant, workspace.version, w -> {
            var current = AssessmentJobs.find(w, id);
            current.put("status", "RUNNING");
            current.put("lease", lease);
            current.put("startedAt", Instant.now().toString());
            current.remove("retryAt");
            current.put("stepAttempts", attempt + 1);
        });
        List<Integer> grouping;
        try {
            grouping = attempt >= 3 ? List.of() : ai.group(ScriptTranscription.pages(script), AssessmentApi.answers(script));
        } catch (GroqClient.Unavailable ex) {
            if (defer(tenant, id, lease, attempt, ex)) return;
            grouping = List.of();
        }
        var completedGrouping = grouping;
        persistLease(tenant, id, lease, (w, current) -> {
            var original = WorkspaceService.script(w, script.get("id").toString());
            if (!requestStillAuthorized(tenant, current, original)) {
                stale(w, current);
                return;
            }
            current.put("answerGroups", completedGrouping);
            current.put("stepAttempts", 0);
            current.put("status", "PENDING");
        });
    }

    private static Map<String, Object> manualExtraction() {
        return Map.of("status", "MANUAL_REVIEW", "candidate", "", "message", OcrWorker.MANUAL,
            "sourceSpans", List.of(), "uncertain", true);
    }

    private static Map<String, Object> missingPage(int page) {
        return Map.of("page", page, "status", "MANUAL_REVIEW", "text", "", "blocks", List.of());
    }

    private boolean defer(String tenant, String id, String lease, int attempt, GroqClient.Unavailable failure) {
        if (failure.retrySeconds() == 0 || attempt >= 2) return false;
        persistLease(tenant, id, lease, (w, current) -> {
            current.put("status", "PENDING");
            current.put("retryAt", Instant.now().plusSeconds(failure.retrySeconds()).toString());
        });
        return true;
    }

    private void persistLease(String tenant, String id, String lease,
        java.util.function.BiConsumer<Workspace, Map<String, Object>> action) {
        for (int retry = 0; retry < 5; retry++) {
            var latest = workspaces.readWithoutAudit(tenant);
            try {
                workspaces.change(tenant, latest.version, w -> {
                    var current = AssessmentJobs.find(w, id);
                    if (lease.equals(current.get("lease"))) action.accept(w, current);
                });
                return;
            } catch (ResponseStatusException ex) {
                if (ex.getStatusCode().value() != 409) throw ex;
            }
        }
    }

    private static void stale(Workspace workspace, Map<String, Object> job) {
        job.put("status", "STALE");
        job.put("completedAt", Instant.now().toString());
        workspace.recordAudit("SYSTEM", "ASSESSMENT_STALE", job.get("scriptId").toString(), job.get("id").toString());
    }

    private static boolean matches(Map<String, Object> job, Map<String, Object> input, Map<String, Object> answer) {
        try { return AssessmentJobs.matches(job, input, answer); }
        catch (IOException ex) { return false; }
    }

    private boolean requestStillAuthorized(String tenant, Map<String, Object> job, Map<String, Object> script) {
        return Objects.equals(job.getOrDefault("bindingVersion", AssessmentJobs.rubricReference(script)), AssessmentJobs.rubricReference(script))
            && AccessScope.canRunMarkerJob(accounts, tenant, script, job.get("requestedBy"));
    }
}
