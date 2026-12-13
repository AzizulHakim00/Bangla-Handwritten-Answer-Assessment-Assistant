package com.assessment;

import com.assessment.service.DocumentWorkerServer;
import java.io.IOException;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class AssessmentApplication {
    public static void validateProfile(java.util.Map<String,String> env) {
        String profile = env.getOrDefault("ASSESSMENT_USAGE", "standard");
        if (!java.util.Set.of("standard","research","commercial").contains(profile))
            throw new IllegalArgumentException("Unknown usage profile");
        if ("commercial".equals(profile) && (!"tesseract".equals(env.getOrDefault("ASSESSMENT_LOCAL_OCR","tesseract"))
            || !"false".equalsIgnoreCase(env.getOrDefault("ASSESSMENT_AI_ENABLED","false"))))
            throw new IllegalArgumentException("Commercial profile requires Tesseract and hosted AI disabled");
    }

    public static void main(String[] args) throws IOException {
        validateProfile(System.getenv());
        if ("true".equalsIgnoreCase(System.getenv("ASSESSMENT_WORKER_ONLY"))) {
            int port = Integer.parseInt(System.getenv().getOrDefault("ASSESSMENT_WORKER_PORT", "8090"));
            DocumentWorkerServer.start(System.getenv("ASSESSMENT_WORKER_TOKEN"), port);
        } else {
            SpringApplication.run(AssessmentApplication.class, args);
        }
    }
}
