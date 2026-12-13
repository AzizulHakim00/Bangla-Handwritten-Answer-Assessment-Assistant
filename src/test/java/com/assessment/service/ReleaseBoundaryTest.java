package com.assessment.service;
import com.assessment.AssessmentApplication;
import java.util.Map;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReleaseBoundaryTest {
    @Test void coverageConfirmationAndGeometryAreMandatory() {
        var script = new java.util.HashMap<String,Object>();
        for (String invalid : java.util.List.of("", "1,0,0,10,10", "3,1,1,1,1", "1,90,1,11,10",
            "1,0,0,0,10", "1,0,0,10,NaN", "1,0,0,100,100"))
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> IdentityMask.configure(script,2,0,invalid,true,true,"teacher"));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            () -> IdentityMask.configure(script,2,10,"",false,true,"teacher"));
        IdentityMask.configure(script,2,0,"1,0,0,20,20\n2,80,80,20,20",true,true,"teacher");
        assertTrue(IdentityMask.covered(script));
        var image = new BufferedImage(101,101,BufferedImage.TYPE_INT_RGB);
        assertEquals(-1, IdentityMask.render(script,1,image).getRGB(20,20));
        assertNotEquals(-1, IdentityMask.render(script,2,image).getRGB(20,20));
        assertEquals(-1, IdentityMask.render(script,2,image).getRGB(100,100));
        assertNotEquals(-1, image.getRGB(100,100));
    }

    @Test void effectiveOverridesFailBeforeProviderCreation() {
        for (String key : java.util.List.of("ASSESSMENT_AI_ENABLED","GROQ_API_KEY","GROQ_API_FALLBACK_KEY",
                "assessment.ocr-command","ASSESSMENT_LOCAL_OCR","assessment.ai-enabled")) {
            var env = new org.springframework.mock.env.MockEnvironment()
                .withProperty("ASSESSMENT_USAGE","commercial").withProperty(key,"true");
            assertThrows(IllegalArgumentException.class, () -> AssessmentApplication.validateEffective(env));
        }
    }

    @Test void wrongImageOrProfileCannotReceiveBytes(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        var marker=temp.resolve("marker");
        var research=temp.resolve("research");
        assertThrows(java.io.IOException.class,()->DocumentWorkerServer.requireReleaseImage(marker,research));
        java.nio.file.Files.writeString(marker,DocumentWorkerServer.RELEASE);
        DocumentWorkerServer.requireReleaseImage(marker,research);
        java.nio.file.Files.createDirectory(research);
        assertThrows(java.io.IOException.class,()->DocumentWorkerServer.requireReleaseImage(marker,research));
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        var received=new java.util.concurrent.atomic.AtomicInteger();
        server.createContext("/",e -> {
            try (e) {
                received.addAndGet(e.getRequestBody().readAllBytes().length);
                e.sendResponseHeaders(403,-1);
            }
        });
        server.start();
        try {
            var client=new WorkerClient("http://127.0.0.1:"+server.getAddress().getPort(),"x".repeat(32));
            client.requireCommercial();
            assertThrows(java.io.IOException.class,()->client.call("validate",new byte[5],"image/png",1,Map.of(),5));
            assertEquals(0,received.get());
        } finally { server.stop(0); }
    }

    @Test void maskIsNonDestructiveAndCoversFractionalRows() {
        var source = new BufferedImage(40, 101, BufferedImage.TYPE_INT_RGB);
        var safe = DocumentService.mask(Map.of("maskHeaderPercent", 10), source);
        assertEquals(-1, safe.getRGB(1,10));
        assertEquals(source.getRGB(1,11),safe.getRGB(1,11));
        assertNotEquals(source.getRGB(1,10),safe.getRGB(1,10));
        assertThrows(RuntimeException.class,()->DocumentService.mask(Map.of("maskHeaderPercent",100),source));
    }
    @Test void commercialWorkerAndApplicationRejectResearchOrHostedEngines() {
        AssessmentApplication.validateProfile(Map.of("ASSESSMENT_USAGE","commercial"));
        assertThrows(IllegalArgumentException.class,()->AssessmentApplication.validateProfile(
            Map.of("ASSESSMENT_USAGE","commercial","ASSESSMENT_LOCAL_OCR","orus")));
        assertThrows(IllegalArgumentException.class,()->AssessmentApplication.validateProfile(
            Map.of("ASSESSMENT_USAGE","commercial","ASSESSMENT_AI_ENABLED","true")));
    }
}
