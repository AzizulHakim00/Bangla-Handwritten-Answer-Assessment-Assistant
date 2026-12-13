package com.assessment;

import com.assessment.model.Workspace;
import com.assessment.config.InstitutionAccounts;
import com.assessment.service.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.ZipInputStream;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DocumentToolsTest {
    @TempDir Path temp;
    @Test void regionMustFitInsideTheOriginal() {
        var image=new BufferedImage(100,200,BufferedImage.TYPE_INT_RGB);
        var crop=DocumentService.crop(image,Map.of("x",.1,"y",.2,"width",.5,"height",.5));
        assertEquals(50,crop.getWidth());assertEquals(100,crop.getHeight());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->DocumentService.crop(image,Map.of("x",.8,"y",0,"width",.5,"height",1)));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->DocumentService.crop(image,Map.of("x",0,"y",0,"width",Double.NaN,"height",1)));
    }
    @Test void nativeImagePageBoundsAreEnforced() throws Exception {
        var documents=new DocumentService(temp.toString());
        ImageIO.write(new BufferedImage(100,100,BufferedImage.TYPE_INT_RGB),"png",temp.resolve("SCR-test").toFile());
        var script=new LinkedHashMap<String,Object>(Map.of("id","SCR-test","mime","image/png"));
        assertEquals(100,documents.page(script,1).getWidth());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->documents.page(script,2));
    }
    @Test void pdfUsesApprovedSnapshotDuringAppeal() throws Exception {
        var w=workspace();var report=new ReportService(new DocumentService(temp.toString()));
        try(var pdf=Loader.loadPDF(report.pdf(w))){var text=new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Score: 6 / 7"));assertFalse(text.contains("Score: 2 / 7"));}
    }
    @Test void detachedSignatureDetectsTamperingAndPersistsIdentity() throws Exception {
        Files.writeString(temp.resolve("SCR-test"),"original document");
        var docs = new DocumentService(temp.toString());
        var report = new ReportService(docs);
        var workspace = workspace();
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> report.signedBundle(workspace));
        var script = workspace.scripts.getFirst();
        var marks = Map.of("question", 1, "score", 6, "rubricVersion", "RUB-test", "markRevision", "MARK-test");
        var answer = new LinkedHashMap<String, Object>(marks);
        answer.put("maximum", 7);
        var snapshot = new LinkedHashMap<String, Object>(Map.of("score", 6, "maximum", 7, "answers", java.util.List.of(answer),
            "approvedBy", "moderator@school.local", "revisionId", "REV-test"));
        // This signed fixture uses the pre-provenance layout of an r6 approval.
        var refs = Map.<String, Object>of("revisionId", "REV-test", "scriptId", "SCR-test", "documentSha256", "legacy",
            "score", 6, "approver", "moderator@school.local", "markRevisions", java.util.List.of(marks));
        var seal = new ArtifactSigner(docs).sign(workspace.id, "MARK_APPROVAL", ArtifactSigner.canonical(refs), refs);
        snapshot.put("seal", Map.of("manifest", seal.manifest(), "signature", seal.signature()));
        script.put("approvedSnapshot", snapshot);
        var legacy = new LinkedHashMap<>(Map.<String, Object>of("id", "SCR-legacy", "exam", "EX-test", "status", "Approved", "score", 4, "maximum", 7));
        workspace.scripts.add(legacy);
        var first=bundle(report.signedBundle(workspace));var second=bundle(report.signedBundle(workspace));
        assertArrayEquals(first.get("public-key.pem"),second.get("public-key.pem"));
        String pem=new String(first.get("public-key.pem"),java.nio.charset.StandardCharsets.US_ASCII).replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        var key=KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pem)));
        var verifier=Signature.getInstance("Ed25519");verifier.initVerify(key);verifier.update(first.get("manifest.json"));assertTrue(verifier.verify(first.get("manifest.sig")));
        byte[] changed=first.get("manifest.json").clone();changed[5]^=1;
        verifier.initVerify(key);verifier.update(changed);assertFalse(verifier.verify(first.get("manifest.sig")));
        var manifest=new tools.jackson.databind.ObjectMapper().readTree(first.get("manifest.json"));
        assertEquals(ReportService.hex(first.get("approved-marks.pdf")),manifest.get("pdfSha256").asText());
        assertEquals(1, manifest.path("results").size());
        assertEquals("NOT_RECORDED", manifest.at("/results/0/questions/0/assessmentProvenance/status").asText());
        try (var pdf = Loader.loadPDF(first.get("approved-marks.pdf"))) {
            assertFalse(new PDFTextStripper().getText(pdf).contains("SCR-legacy"));
        }
        snapshot.put("score", 5);
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> report.signedBundle(workspace));
    }

    @Test void signedMarkSheetBindsRecordedProvenance() throws Exception {
        Files.writeString(temp.resolve("SCR-test"), "original document");
        var documents = new DocumentService(temp.toString());
        var reports = new ReportService(documents);
        var signer = new ArtifactSigner(documents);
        var workspace = workspace();
        var script = workspace.scripts.getFirst();
        var provenance = new LinkedHashMap<>(Map.of("status", "RECORDED", "reviewMode", "MANUAL_FROM_ORIGINAL"));
        var answer = Map.of("question", 1, "maximum", 7, "score", 6, "rubricVersion", "RUB-test", "markRevision", "MARK-test",
            "markProvenance", provenance);
        var approval = new LinkedHashMap<String, Object>(Map.of("score", 6, "maximum", 7, "answers", java.util.List.of(answer),
            "approvedBy", "moderator@school.local", "revisionId", "REV-test", "provenanceVersion", ReportService.PROVENANCE_VERSION));
        var refs = ReportService.approvalReferences(script, approval);
        var seal = signer.sign(workspace.id, "MARK_APPROVAL", ArtifactSigner.canonical(refs), refs);
        approval.put("seal", Map.of("manifest", seal.manifest(), "signature", seal.signature()));
        script.put("approvedSnapshot", approval);
        var signed = bundle(reports.signedBundle(workspace));
        var manifest = signer.verify(workspace.id, signed.get("approved-marks.pdf"), signed.get("manifest.json"), signed.get("manifest.sig"));
        assertEquals("MANUAL_FROM_ORIGINAL", manifest.at("/results/0/questions/0/assessmentProvenance/reviewMode").asText());
        provenance.put("reviewMode", "VERIFIED_TRANSCRIPTION");
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> reports.signedBundle(workspace));
    }
    @Test @SuppressWarnings("unchecked") void failedOcrNeverReplacesTranscriptionOrScore() throws Exception {
        var documents=new DocumentService(temp.toString());
        ImageIO.write(new BufferedImage(100,100,BufferedImage.TYPE_INT_RGB),"png",temp.resolve("SCR-test").toFile());
        var a=new LinkedHashMap<String,Object>(Map.of("question",1,"ocr","Verified manual text","score",5,"maximum",7));
        a.put("ocrJob",new LinkedHashMap<>(Map.of("id","job-1","status","RUNNING","requestedBy","marker@school.local",
            "lease","crashed-worker","attempts",1,"startedAt","2000-01-01T00:00:00Z","region",Map.of("page",1,"x",0,"y",0,"width",1,"height",1))));
        var s=new LinkedHashMap<String,Object>(Map.of("id","SCR-test","mime","image/png","answers",new ArrayList<>(java.util.List.of(a))));
        var w=new Workspace();w.version=1L;w.scripts.add(s);
        var service=mock(WorkspaceService.class);when(service.read()).thenReturn(w);
        when(service.change(anyLong(),any())).thenAnswer(i->{((Consumer<Workspace>)i.getArgument(1)).accept(w);return w;});
        var worker = new OcrWorker(service, documents, markerAccounts(true), temp.resolve("missing-engine").toString());
        worker.tick();
        worker.tick();
        assertEquals("FAILED",((Map<?,?>)a.get("ocrJob")).get("status"));assertEquals("Verified manual text",a.get("ocr"));assertEquals(5,a.get("score"));
        assertEquals(2, ((Map<?, ?>) a.get("ocrJob")).get("attempts"));
        assertEquals(1, w.audit.size());
    }

    @Test @SuppressWarnings("unchecked") void disabledMarkerJobIsStoppedBeforeReadingTheDocument() {
        var docs = mock(DocumentService.class);
        var service = mock(WorkspaceService.class);
        var workspace = new Workspace();
        workspace.version = 1L;
        var ocr = new LinkedHashMap<String,Object>(Map.of("id", "job-disabled", "status", "PENDING", "requestedBy", "marker@school.local"));
        workspace.scripts.add(new LinkedHashMap<>(Map.of("id", "SCR-disabled", "status", "To Review", "marker", "marker@school.local",
            "answers", java.util.List.of(Map.of("question", 1, "ocrJob", ocr)))));
        when(service.read()).thenReturn(workspace);
        when(service.change(anyLong(),any())).thenAnswer(call -> {
            ((Consumer<Workspace>) call.getArgument(1)).accept(workspace);
            return workspace;
        });
        new OcrWorker(service, docs, markerAccounts(false), "tesseract").tick();
        assertEquals("STALE", ocr.get("status"));
        assertEquals("OCR_STALE", workspace.audit.getFirst().get("action"));
        verifyNoInteractions(docs);
    }

    @Test @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="OCR_NATIVE_TEST", matches="true")
    void bengaliOcrRetainsBengaliTextAndAnEnglishTerm() throws Exception {
        var image = new BufferedImage(950, 230, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        String bengali = "বাংলা দ্বিতীয় পত্র";
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLACK);
            var font = new Font("Noto Sans Bengali", Font.PLAIN, 48);
            String localFont = System.getenv("P33_BENGALI_FONT");
            if (localFont != null) font = Font.createFont(Font.TRUETYPE_FONT, new java.io.File(localFont)).deriveFont(48f);
            assertEquals(-1, font.canDisplayUpTo(bengali), "Install Noto Sans Bengali for the OCR test");
            graphics.setFont(font);
            graphics.drawString(bengali, 55, 90);
            graphics.setFont(new Font("SansSerif", Font.PLAIN, 48));
            graphics.drawString("Photosynthesis", 55, 175);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(image, "png", temp.resolve("SCR-bengali").toFile());
        var script = Map.<String, Object>of("id", "SCR-bengali", "mime", "image/png");
        var wholePage = Map.<String, Object>of("page", 1, "x", 0, "y", 0, "width", 1, "height", 1);
        var worker = new OcrWorker(mock(WorkspaceService.class), new DocumentService(temp.toString()), markerAccounts(true), "tesseract");
        var result = worker.recognize(script, java.util.List.of(wholePage));
        var text = java.text.Normalizer.normalize(result.get("candidate").toString(), java.text.Normalizer.Form.NFC);
        assertTrue(text.contains(java.text.Normalizer.normalize(bengali, java.text.Normalizer.Form.NFC)), text);
        assertTrue(text.contains("Photosynthesis"), text);
        assertEquals("NEEDS_REVIEW", result.get("status"));
        var span = (Map<?, ?>) ((java.util.List<?>) result.get("sourceSpans")).getFirst();
        assertInstanceOf(Number.class, span.get("ocrConfidence"));
        double confidence = ((Number) span.get("ocrConfidence")).doubleValue();
        assertTrue(confidence >= 0 && confidence <= 100);
    }

    @Test @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="OCR_NATIVE_TEST", matches="true")
    @SuppressWarnings("unchecked") void installedEngineProducesOnlyAnUnverifiedCandidate() throws Exception {
        var documents=new DocumentService(temp.toString());var image=new BufferedImage(800,140,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,800,140);g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif",Font.BOLD,48));g.drawString("HELLO WORLD",40,90);g.dispose();
        ImageIO.write(image,"png",temp.resolve("SCR-native").toFile());
        var a=new LinkedHashMap<String,Object>(Map.of("question",1,"ocr","Human text","score",5));
        a.put("ocrJob",new LinkedHashMap<>(Map.of("id","native","status","PENDING","requestedBy","marker@school.local","region",Map.of("page",1,"x",0,"y",0,"width",1,"height",1))));
        var w=new Workspace();w.version=1L;w.scripts.add(new LinkedHashMap<>(Map.of("id","SCR-native","mime","image/png","answers",new ArrayList<>(java.util.List.of(a)))));
        var service=mock(WorkspaceService.class);when(service.read()).thenReturn(w);
        when(service.change(anyLong(),any())).thenAnswer(i->{((Consumer<Workspace>)i.getArgument(1)).accept(w);return w;});
        new OcrWorker(service,documents,markerAccounts(true),"tesseract").tick();
        var job=(Map<?,?>)a.get("ocrJob");assertEquals("NEEDS_REVIEW",job.get("status"));assertTrue(job.get("candidate").toString().contains("HELLO"));
        assertEquals("Human text",a.get("ocr"));assertEquals(5,a.get("score"));
    }
    private static InstitutionAccounts markerAccounts(boolean active) {
        var accounts = mock(InstitutionAccounts.class);
        when(accounts.members()).thenReturn(java.util.List.of(new InstitutionAccounts.Member("marker@school.local", "school", "MARKER", active, "")));
        return accounts;
    }

    private static Workspace workspace(){var w=new Workspace();w.version=3L;
        w.scripts.add(new LinkedHashMap<>(Map.of("id","SCR-test","exam","EX-test","status","Appeal Review","score",2,"maximum",7,
            "approvedSnapshot",Map.of("score",6,"maximum",7))));return w;}
    private static Map<String,byte[]> bundle(byte[] zip)throws Exception{Map<String,byte[]> entries=new HashMap<>();try(var in=new ZipInputStream(new ByteArrayInputStream(zip))){java.util.zip.ZipEntry e;while((e=in.getNextEntry())!=null)entries.put(e.getName(),in.readAllBytes());}return entries;}
}
