package com.assessment.service;
import com.assessment.AssessmentApplication;
import java.util.Map;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReleaseBoundaryTest {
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
