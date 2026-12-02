package com.assessment.controller;

import com.assessment.config.InstitutionAccounts;
import com.assessment.model.Workspace;
import com.assessment.service.DocumentService;
import com.assessment.service.GroqClient;
import com.assessment.service.OcrWorker;
import com.assessment.service.WorkspaceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiAssessmentTest {
    private final ObjectMapper json = new ObjectMapper();
    private final GroqClient groq = mock(GroqClient.class);
    private final DocumentService documents = mock(DocumentService.class);
    private final AiAssessment ai = new AiAssessment(groq, documents);

    @Test void readsPagesInOrderAndGroupsOutOfOrderAnswersWithExactEvidence() throws Exception {
        when(groq.visionModel()).thenReturn("test-vision");
        when(groq.textModel()).thenReturn("test-text");
        when(documents.page(anyMap(), anyInt())).thenReturn(new BufferedImage(400, 600, BufferedImage.TYPE_INT_RGB));
        when(groq.vision(anyString(), startsWith("data:image/jpeg;base64,")))
            .thenReturn(block("প্রশ্ন ২। পানি ও আলো দরকার।", false), block("ক্লোরোফিল আলো শোষণ করে।", false),
                block("প্রশ্ন ১। উদ্ভিদ খাদ্য তৈরি করে।", false));
        var script = Map.<String, Object>of("id", "SCR-test");
        String digest = "0".repeat(64);
        var pages = List.of(ai.readPage(script, 1, digest), ai.readPage(script, 2, digest), ai.readPage(script, 3, digest));
        var first = answer(1);
        var second = answer(2);
        when(groq.text(contains("Route ordered"), any())).thenReturn(json.readTree("""
            {"assignments":[{"id":2,"question":1},{"id":0,"question":2},{"id":1,"question":2}]}
            """));
        var grouped = ai.group(pages, List.of(first, second));
        assertEquals(List.of(2, 2, 1), grouped);
        var extraction = ai.groupedAnswer(pages, grouped, 2);
        assertEquals("প্রশ্ন ২। পানি ও আলো দরকার।\nক্লোরোফিল আলো শোষণ করে।", extraction.get("candidate"));
        assertEquals("প্রশ্ন ১। উদ্ভিদ খাদ্য তৈরি করে।", ai.groupedAnswer(pages, grouped, 1).get("candidate"));
        when(groq.text(contains("Apply the supplied rubric"), any())).thenReturn(json.readTree("""
            {"criteria":[{"criterion":1,"score":2.5,"quote":"আলো শোষণ করে","reason":"আলো শোষণের কথা আছে।"}]}
            """));
        assertScoreAndPage(ai.suggest(second, extraction, false), 2);
        verify(documents).page(argThat(row -> digest.equals(row.get("sha256"))), eq(3));
        when(groq.text(contains("Route ordered"), any())).thenReturn(json.readTree("""
            {"assignments":[{"id":0,"question":1},{"id":1,"question":2},{"id":2,"question":1}]}
            """));
        var conflicting = ai.group(pages, List.of(first, second));
        assertEquals(List.of(-1, 2, 1), conflicting);
        assertEquals("MANUAL_REVIEW", ai.groupedAnswer(pages, conflicting, 1).get("status"));
    }

    @Test void rejectsUnlinkedQuotesAndScoresAboveRubricMaximum() throws Exception {
        when(groq.textModel()).thenReturn("test-text");
        when(groq.text(anyString(), any())).thenReturn(json.readTree("""
            {"criteria":[{"criterion":1,"score":11,"quote":"আলো","reason":"Rubric"}]}
            """), json.readTree("""
            {"criteria":[{"criterion":1,"score":1,"quote":"সূর্য","reason":"Rubric"}]}
            """));
        var extraction = Map.of("candidate", "আলো", "sourceSpans", List.of(Map.of("start", 0, "end", 3,
            "source", ScriptTranscription.pageRegion(2))));
        assertEquals("ABSTAINED", ai.suggest(answer(2), extraction, false).get("status"));
        assertEquals("ABSTAINED", ai.suggest(answer(2), extraction, false).get("status"));
    }

    @Test void retriesAnUnclearCropAndDefersAmbiguousAssignmentsAndQuota() throws Exception {
        when(groq.visionModel()).thenReturn("test-vision");
        when(groq.textModel()).thenReturn("test-text");
        when(documents.page(anyMap(), eq(1))).thenReturn(new BufferedImage(400, 600, BufferedImage.TYPE_INT_RGB));
        when(groq.vision(anyString(), anyString())).thenReturn(block("[অপাঠ্য]", true), block("পানি দরকার।", false));
        var page = ai.readPage(Map.of("id", "SCR-test"), 1, "0".repeat(64));
        verify(groq, times(2)).vision(anyString(), anyString());
        assertEquals("পানি দরকার।", page.get("text"));
        var unsure = ai.groupedAnswer(List.of(page), List.of(-1), 1);
        assertEquals("MANUAL_REVIEW", unsure.get("status"));
        assertEquals("ABSTAINED", ai.suggest(answer(1), unsure, false).get("status"));
        verify(groq, never()).text(anyString(), any());
        assertFalse(OcrWorker.claimable(Map.of("status", "PENDING", "retryAt", Instant.now().plusSeconds(60).toString())));
        assertTrue(OcrWorker.claimable(Map.of("status", "PENDING", "retryAt", Instant.now().minusSeconds(1).toString())));
    }

    @Test void backgroundJobResumesAfterQuotaDelayAndSavesAnAdvisoryDraft() throws Exception {
        when(groq.enabled()).thenReturn(true);
        when(groq.visionModel()).thenReturn("test-vision");
        when(groq.textModel()).thenReturn("test-text");
        when(documents.page(anyMap(), eq(1))).thenReturn(new BufferedImage(400, 600, BufferedImage.TYPE_INT_RGB));
        when(groq.vision(anyString(), anyString())).thenThrow(new GroqClient.Unavailable(60))
            .thenReturn(block("উদ্ভিদ খাদ্য তৈরি করে।", false));
        when(groq.text(contains("Apply the supplied rubric"), any())).thenReturn(json.readTree("""
            {"criteria":[{"criterion":1,"score":3,"quote":"খাদ্য তৈরি করে","reason":"সঠিক ব্যাখ্যা।"}]}
            """));
        var answer = new LinkedHashMap<>(answer(1));
        var script = new LinkedHashMap<String, Object>(Map.of("id", "SCR-job", "status", "To Review",
            "marker", "marker@school.local", "answers", List.of(answer)));
        var job = new LinkedHashMap<String, Object>();
        job.put("id", "JOB-test");
        job.put("scriptId", "SCR-job");
        job.put("requestedBy", "marker@school.local");
        job.put("status", "PENDING");
        job.put("modelVersion", ai.version());
        job.put("inputFormat", 2);
        job.put("inputSha256", "0".repeat(64));
        job.put("documentSha256", "1".repeat(64));
        job.put("inputs", List.of(Map.of("question", 1, "hash", AssessmentJobs.fingerprint(answer))));
        job.put("outputs", new ArrayList<Map<String, Object>>());
        job.put("pageCount", 1);
        job.put("attempts", 0);
        var state = new Workspace();
        state.id = "school";
        state.version = 1L;
        state.scripts.add(script);
        state.jobs.add(job);
        var workspaces = mock(WorkspaceService.class);
        when(workspaces.readWithoutAudit("school")).thenReturn(state);
        when(workspaces.change(eq("school"), anyLong(), any())).thenAnswer(invocation -> {
            Consumer<Workspace> action = invocation.getArgument(2);
            action.accept(state);
            state.version++;
            return state;
        });
        var accounts = mock(InstitutionAccounts.class);
        when(accounts.members()).thenReturn(List.of(new InstitutionAccounts.Member("marker@school.local", "school", "MARKER", true, "")));
        var worker = new AssessmentJobWorker(workspaces, mock(OcrWorker.class), accounts, ai);
        worker.processNext(state);
        assertEquals("PENDING", job.get("status"));
        assertFalse(OcrWorker.claimable(job));
        worker.processNext(state);
        verify(groq, times(1)).vision(anyString(), anyString());
        job.put("retryAt", Instant.now().minusSeconds(1).toString());
        worker.processNext(state);
        worker.processNext(state);
        worker.processNext(state);
        assertEquals(100, job.get("progress"));
        assertEquals("NEEDS_REVIEW", job.get("status"));
        assertEquals("ADVISORY", ((Map<?, ?>) answer.get("suggestion")).get("status"));
        assertFalse(answer.containsKey("score"));
    }

    private com.fasterxml.jackson.databind.JsonNode block(String text, boolean uncertain) {
        return json.valueToTree(Map.of("blocks", List.of(Map.of("text", text,
            "x", .1, "y", .2, "width", .7, "height", .15, "uncertain", uncertain))));
    }

    private static Map<String, Object> answer(int question) {
        return Map.of("question", question, "description", "ব্যাখ্যা করো", "rubricVersion", "RUB-test",
            "criteria", List.of(Map.of("text", "ব্যাখ্যা", "marks", 10)));
    }

    private static void assertScoreAndPage(Map<String, Object> suggestion, int page) {
        assertEquals("ADVISORY", suggestion.get("status"));
        var row = (Map<?, ?>) ((List<?>) suggestion.get("criteria")).getFirst();
        assertEquals(new BigDecimal("2.5"), row.get("score"));
        assertEquals(page, ((Map<?, ?>) row.get("source")).get("page"));
    }
}
