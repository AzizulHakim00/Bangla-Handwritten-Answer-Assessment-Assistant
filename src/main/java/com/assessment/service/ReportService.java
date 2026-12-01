package com.assessment.service;

import com.assessment.model.Workspace;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReportService {
    public static final int PROVENANCE_VERSION = 1;
    private final DocumentService documents;
    private final ArtifactSigner signer;
    public ReportService(DocumentService documents) {
        this.documents = documents;
        this.signer = new ArtifactSigner(documents);
    }
    public byte[] pdf(Workspace w) throws IOException {
        return pdf(w, Instant.now(), false);
    }

    private byte[] pdf(Workspace w, Instant generatedAt, boolean signedOnly) throws IOException {
        try(var document=new PDDocument();var output=new ByteArrayOutputStream()) {
            List<String> lines=new ArrayList<>();lines.add("APPROVED MARK SHEET");lines.add("Issuer: " + w.id + " | Workspace version: " + w.version);
            lines.add("Generated: "+generatedAt);lines.add(signedOnly?"Verify this PDF with its signed bundle.":"Standalone PDF copy; signature verification requires the signed bundle.");lines.add("");
            for(var s:w.scripts){Map<?,?> approved=approved(s);if(approved==null)continue;
                lines.add(s.get("id").toString());lines.add("Exam: "+s.get("exam"));
                lines.add("Score: "+approved.get("score")+" / "+approved.get("maximum")+" | Approved revision");
                lines.add("Candidate: " + s.getOrDefault("candidateToken", s.get("id")));
                lines.add("Revision: " + revisionId(approved) + (hasSeal(approved)?"":" (unsigned legacy approval)"));
                lines.add("Approved at: " + Objects.toString(approved.get("approvedAt"), "Not recorded"));
                lines.add("Source SHA-256: " + s.getOrDefault("sha256", "Not recorded"));
                for (var question : questionReferences(approved)) {
                    lines.add("Q" + question.get("question") + " rubric: " + question.get("rubricVersion"));
                    lines.add("Mark revision: " + question.get("markRevision"));
                }
                lines.add("");}
            if(lines.size()==5)lines.add("No approved marks available.");
            var font=new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for(int start=0;start<lines.size();start+=48){var page=new PDPage(PDRectangle.A4);document.addPage(page);
                try(var stream=new PDPageContentStream(document,page)){stream.beginText();stream.setFont(font,10);stream.setLeading(15);stream.newLineAtOffset(40,790);
                    for(int i=start;i<Math.min(start+48,lines.size());i++){stream.showText(lines.get(i));stream.newLine();}stream.endText();}}
            document.save(output);return output.toByteArray();
        }
    }
    public byte[] signedBundle(Workspace w) throws Exception {
        List<Map<String, Object>> results = new ArrayList<>();
        var signed = new Workspace();
        signed.id = w.id;
        signed.version = w.version;
        for (var script : w.scripts) {
            var approved = approved(script);
            if (approved == null || !hasSeal(approved)) continue;
            verifyApproval(w.id, script, approved);
            String sourceDigest = hex(documents.original(script));
            results.add(Map.of("scriptId", script.get("id"), "examId", script.get("exam"),
                "candidateToken", script.getOrDefault("candidateToken", script.get("id")),
                "revisionId", revisionId(approved), "score", approved.get("score"), "maximum", approved.get("maximum"),
                "approvedBy", approved.get("approvedBy"), "approvedAt", Objects.toString(approved.get("approvedAt"), ""),
                "documentSha256", sourceDigest, "questions", questionReferences(approved)));
            var reportRow = new LinkedHashMap<>(script);
            reportRow.put("sha256", sourceDigest);
            signed.scripts.add(reportRow);
        }
        if (results.isEmpty()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
            "No marks with a verified approval signature are available for the signed bundle");
        byte[] pdf = pdf(signed, Instant.now(), true);
        return ArtifactSigner.bundle("approved-marks.pdf", pdf,
            signer.sign(w.id, "MARK_SHEET", pdf, Map.of("workspaceVersion", w.version, "results", results)));
    }

    private void verifyApproval(String tenant, Map<String, Object> script, Map<?, ?> approved) throws Exception {
        var seal = (Map<?, ?>) approved.get("seal");
        try {
            var manifest = signer.verify(tenant, ArtifactSigner.canonical(approvalReferences(script, approved)),
                Objects.toString(seal.get("manifest"), "").getBytes(StandardCharsets.UTF_8),
                Base64.getDecoder().decode(Objects.toString(seal.get("signature"), "")));
            if (!"MARK_APPROVAL".equals(manifest.path("purpose").asText())) throw new ArtifactSigner.VerificationException("ALTERED");
        } catch (ArtifactSigner.VerificationException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Stored approval signature could not be verified", ex);
        }
    }

    public static Map<String, Object> approvalReferences(Map<String, Object> script, Map<?, ?> approved) {
        var questions = questionReferences(approved);
        var legacyQuestions = questions.stream().map(question -> Map.of(
            "question", question.get("question"), "score", question.get("score"),
            "rubricVersion", question.get("rubricVersion"), "markRevision", question.get("markRevision"))).toList();
        var references = new LinkedHashMap<String, Object>(Map.of("revisionId", revisionId(approved), "scriptId", script.get("id"),
            "documentSha256", script.getOrDefault("sha256", "legacy"), "score", approved.get("score"),
            "approver", Objects.toString(approved.get("approvedBy"), "legacy"), "markRevisions", legacyQuestions));
        if (approved.containsKey("provenanceVersion")) {
            references.put("provenanceVersion", approved.get("provenanceVersion"));
            references.put("markRevisions", questions);
        }
        return references;
    }

    public static List<Map<String, Object>> questionReferences(Map<?, ?> approved) {
        if (!(approved.get("answers") instanceof List<?> items)) return List.of();
        return items.stream().<Map<String, Object>>map(item -> {
            var answer = (Map<?, ?>) item;
            var question = new LinkedHashMap<String, Object>();
            question.put("question", answer.get("question"));
            question.put("score", answer.get("score"));
            question.put("maximum", answer.get("maximum"));
            question.put("rubricVersion", Objects.toString(answer.get("rubricVersion"), "legacy"));
            question.put("markRevision", Objects.toString(answer.get("markRevision"), "legacy"));
            question.put("assessmentProvenance", approved.containsKey("provenanceVersion")
                && answer.get("markProvenance") instanceof Map<?, ?> recorded ? recorded : Map.of("status", "NOT_RECORDED"));
            return question;
        }).toList();
    }

    public static boolean hasSeal(Map<?, ?> approval) { return approval.get("seal") instanceof Map<?, ?>; }

    public static Workspace selection(Workspace workspace, String exam) {
        var visible = AccessScope.view(workspace);
        if (exam != null && !exam.isBlank())
            visible.scripts = visible.scripts.stream().filter(script -> exam.equals(script.get("exam"))).toList();
        return visible;
    }

    public static Map<?, ?> approved(Map<String, Object> script) {
        return script.get("approvedSnapshot") instanceof Map<?, ?> snapshot ? snapshot :
            "Approved".equals(script.get("status")) ? script : null;
    }

    public static String revisionId(Map<?, ?> approved) {
        return approved.containsKey("revisionId") ? approved.get("revisionId").toString() : "legacy";
    }

    public static String hex(byte[] data) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
