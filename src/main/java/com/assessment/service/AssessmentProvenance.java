package com.assessment.service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AssessmentProvenance {
    private AssessmentProvenance() {}

    public static Map<String, Object> capture(Map<String, Object> answer, String transcription, boolean manualReview) {
        var recorded = new LinkedHashMap<String, Object>();
        recorded.put("status", "RECORDED");
        recorded.put("reviewMode", manualReview ? "MANUAL_FROM_ORIGINAL" : "VERIFIED_TRANSCRIPTION");
        String reviewedHash = ReportService.hex(transcription.getBytes(StandardCharsets.UTF_8));
        if (!transcription.isBlank()) recorded.put("verifiedTranscriptionSha256", reviewedHash);

        if (answer.get("ocrJob") instanceof Map<?, ?> job && "NEEDS_REVIEW".equals(job.get("status"))
            && job.get("id") instanceof String id && job.get("modelVersion") instanceof String version
            && job.get("inputSha256") instanceof String hash && hash.matches("[0-9a-f]{64}")) {
            recorded.put("sourceOcr", Map.of("resultId", id, "modelVersion", version, "inputSha256", hash));
        }
        if (answer.get("suggestion") instanceof Map<?, ?> suggestion && suggestion.get("id") instanceof String id
            && suggestion.get("modelVersion") instanceof String version
            && suggestion.get("basisSha256") instanceof String hash && hash.matches("[0-9a-f]{64}")) {
            recorded.put("suggestionPolicy", Map.of("suggestionId", id, "version", version,
                "basisSha256", hash, "matchesReviewedTranscription", hash.equals(reviewedHash)));
        }
        return recorded;
    }
}
