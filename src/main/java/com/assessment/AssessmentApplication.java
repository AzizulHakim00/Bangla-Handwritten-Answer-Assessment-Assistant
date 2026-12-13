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
            || !"tesseract".equals(env.getOrDefault("assessment.ocr-command","tesseract"))
            || !"tesseract".equals(env.getOrDefault("ASSESSMENT_OCR_COMMAND","tesseract"))
            || !env.getOrDefault("GROQ_API_KEY","").isBlank()
            || !env.getOrDefault("GROQ_API_FALLBACK_KEY","").isBlank()
            || !"false".equalsIgnoreCase(env.getOrDefault("ASSESSMENT_AI_ENABLED","false"))))
            throw new IllegalArgumentException("Commercial profile requires Tesseract and hosted AI disabled");
    }

    public static boolean commercial(org.springframework.core.env.Environment env) {
        return env.matchesProfiles("commercial") || "commercial".equals(System.getenv("ASSESSMENT_USAGE"))
            || "commercial".equals(env.getProperty("ASSESSMENT_USAGE"))
            || "commercial".equals(env.getProperty("assessment.usage"));
    }

    public static void validateEffective(org.springframework.core.env.Environment env) {
        var values = new java.util.HashMap<String,String>();
        for (String key : java.util.List.of("ASSESSMENT_USAGE","ASSESSMENT_LOCAL_OCR","ASSESSMENT_AI_ENABLED",
                "ASSESSMENT_OCR_COMMAND","assessment.ocr-command","GROQ_API_KEY","GROQ_API_FALLBACK_KEY")) {
            String value = env.getProperty(key);
            if (value != null) values.put(key,value);
        }
        validateProfile(values);
        if (!commercial(env)) return;
        if (!"commercial".equals(values.getOrDefault("ASSESSMENT_USAGE","commercial"))
            || !"commercial".equals(env.getProperty("assessment.usage","commercial")))
            throw new IllegalArgumentException("Conflicting usage profiles");
        values.put("ASSESSMENT_USAGE","commercial");
        validateProfile(values);
        var process = new java.util.HashMap<>(System.getenv());
        process.put("ASSESSMENT_USAGE","commercial");
        validateProfile(process);
        if (!"tesseract".equals(env.getProperty("assessment.local-ocr","tesseract"))
            || !"false".equalsIgnoreCase(env.getProperty("assessment.ai-enabled","false"))
            || !env.getProperty("groq.api.key","").isBlank() || !env.getProperty("groq.api.fallback.key","").isBlank())
            throw new IllegalArgumentException("Commercial provider or OCR override");
    }

    @org.springframework.context.annotation.Bean
    static org.springframework.beans.factory.config.BeanFactoryPostProcessor validateRuntime(
            org.springframework.core.env.Environment env) {
        return factory -> validateEffective(env);
    }

    public static void main(String[] args) throws IOException {
        validateProfile(System.getenv());
        if ("true".equalsIgnoreCase(System.getenv("ASSESSMENT_WORKER_ONLY"))) {
            if ("commercial".equals(System.getenv("ASSESSMENT_USAGE"))) {
                if (args.length != 0) throw new IllegalArgumentException("Unexpected commercial worker arguments");
                DocumentWorkerServer.requireReleaseImage(java.nio.file.Path.of("/app/commercial-runtime.txt"),
                    java.nio.file.Path.of("/opt/ocr"));
            }
            int port = Integer.parseInt(System.getenv().getOrDefault("ASSESSMENT_WORKER_PORT", "8090"));
            DocumentWorkerServer.start(System.getenv("ASSESSMENT_WORKER_TOKEN"), port);
        } else {
            SpringApplication.run(AssessmentApplication.class, args);
        }
    }
}
