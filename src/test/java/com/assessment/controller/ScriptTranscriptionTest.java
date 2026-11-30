package com.assessment.controller;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScriptTranscriptionTest {
    @Test void recognizesBanglaHeadingsAndRetainsContinuationPages() {
        var first = Map.<String, Object>of("question", 1, "description", "রচনা");
        var second = Map.<String, Object>of("question", 2, "description", "ভাষণ");
        var pages = List.of(
            Map.<String, Object>of("page", 1, "text", "> | রচনা — গরু\nভূমিকা"),
            Map.<String, Object>of("page", 2, "text", "১ | রচনা (ক্রমশ)\nগরু আমাদের উপকার করে।\n২ | ভাষণ\nশিক্ষকবৃন্দ"));
        var draft = ScriptTranscription.forAnswer(pages, List.of(first, second), 1);
        assertTrue(draft.get("candidate").toString().contains("গরু আমাদের উপকার"));
        assertFalse(draft.get("candidate").toString().contains("শিক্ষকবৃন্দ"));
        var spans = (List<?>) draft.get("sourceSpans");
        assertEquals(2, spans.size());
        assertEquals(ScriptTranscription.pageRegion(2), ((Map<?, ?>) spans.get(1)).get("source"));
    }

    @Test void assignsOutOfOrderHeadingsWithoutMovingNumberedListItems() {
        var answers = List.of(Map.<String, Object>of("question", 1, "description", "সংজ্ঞা"),
            Map.<String, Object>of("question", 2, "description", "ধাপ"));
        var pages = List.of(
            Map.<String, Object>of("page", 1, "text", "প্রশ্ন ২: প্রক্রিয়া\n১. প্রথম ধাপ"),
            Map.<String, Object>of("page", 2, "text", "২. পরবর্তী ধাপ"),
            Map.<String, Object>of("page", 3, "text", "উত্তর ১: খাদ্য তৈরির প্রক্রিয়া"));
        var first = ScriptTranscription.forAnswer(pages, answers, 1);
        var second = ScriptTranscription.forAnswer(pages, answers, 2);
        assertEquals("উত্তর ১: খাদ্য তৈরির প্রক্রিয়া", first.get("candidate"));
        assertEquals("প্রশ্ন ২: প্রক্রিয়া\n১. প্রথম ধাপ\n২. পরবর্তী ধাপ", second.get("candidate"));
        assertEquals(ScriptTranscription.pageRegion(3), ((Map<?, ?>) ((List<?>) first.get("sourceSpans")).getFirst()).get("source"));
        assertEquals(2, ((List<?>) second.get("sourceSpans")).size());
    }

    @Test void preservesLaterPageEvidenceEvenWithAnExistingFirstPageCrop() {
        var crop = Map.<String, Object>of("page", 1, "x", 0, "y", 0, "width", 1, "height", 0.5);
        var answer = new LinkedHashMap<String, Object>(Map.of("question", 1, "ocr", "",
            "criteria", List.of(Map.of("text", "গরু", "marks", 5)), "regions", List.of(crop)));
        var pages = List.of(Map.<String,Object>of("page", 1, "text", "রচনা"),
            Map.<String,Object>of("page", 2, "text", "গরু একটি গৃহপালিত প্রাণী।"));
        var draft = ScriptTranscription.forAnswer(pages, List.of(answer), 1);
        answer.put("ocrJob", draft);
        assertEquals(List.of(crop, ScriptTranscription.pageRegion(1), ScriptTranscription.pageRegion(2)),
            DocumentApi.evidenceRegions(answer));
        var result = Suggestions.evaluate(answer, draft);
        assertEquals(true, result.get("provisional"));
        var row = (Map<?, ?>) ((List<?>) result.get("criteria")).getFirst();
        assertEquals("SUGGESTED", row.get("status"));
        assertEquals(ScriptTranscription.pageRegion(2), row.get("source"));
        assertEquals("", answer.get("ocr"));
        answer.put("ocr", "গরু ভালো");
        assertEquals("ADVISORY", Suggestions.evaluate(answer, draft).get("status"));
        assertEquals("ABSTAINED", Suggestions.evaluate(answer, Map.of("candidate", "ভূমিকা", "sourceSpans", draft.get("sourceSpans"))).get("status"));
    }
}
