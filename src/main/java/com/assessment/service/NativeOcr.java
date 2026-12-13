package com.assessment.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import java.util.*;

final class NativeOcr {
    static final String CONFIDENCE_HEADER = "X-OCR-Confidence";
    static final boolean ORUS = usesOrus(System.getenv("ASSESSMENT_LOCAL_OCR"));
    static final String ENGINE = "X-OCR-Engine";
    record Reading(String text, Double confidence, String wire, List<Map<String,Object>> lines) {
        Reading(String text, Double confidence) { this(text, confidence, text, List.of()); }
    }

    static Reading decodeLines(String wire) throws IOException {
        List<Map<String,Object>> lines = new ArrayList<>();
        var text = new StringJoiner("\n");
        double sum = 0;
        for (String line : wire.lines().toList()) {
            String[] f = line.split("\t", 6);
            if (f.length != 6 || f[5].isBlank() || lines.size() >= 250) throw new IOException("Invalid line");
            Double conf = confidence(f[0]);
            if (conf == null) throw new IOException("Invalid confidence");
            double[] b = new double[4];
            for (int i=0; i<4; i++) {
                Double v = confidence(f[i+1]);
                if (v == null || v > 1) throw new IOException("Invalid coordinate");
                b[i] = v;
            }
            if (b[2] <= b[0] || b[3] <= b[1]) throw new IOException("Empty line bounds");
            lines.add(Map.of("text", f[5], "confidence", conf, "x", b[0], "y", b[1],
                "width", b[2]-b[0], "height", b[3]-b[1]));
            sum += conf;
            text.add(f[5]);
        }
        return new Reading(text.toString(), lines.isEmpty() ? null : Math.round(sum*10/lines.size())/10.0,
            wire, lines);
    }

    private NativeOcr() {}

    static boolean usesOrus(String configured) {
        if (configured == null || configured.isBlank() || "tesseract".equals(configured)) return false;
        if ("orus".equals(configured)) return true;
        throw new IllegalArgumentException("ASSESSMENT_LOCAL_OCR must be tesseract or orus");
    }

    static Reading read(String command, BufferedImage image, long deadline)
        throws IOException, InterruptedException {
        Path temp = Files.createTempDirectory("answer-ocr-");
        Process process = null;
        try {
            Path input = temp.resolve("input.png"), output = temp.resolve("result");
            ImageIO.write(image, "png", input.toFile());
            var builder = (ORUS ? new ProcessBuilder(
                System.getenv().getOrDefault("ORUS_PYTHON", "/opt/venv/bin/python"),
                System.getenv().getOrDefault("ORUS_SCRIPT", "/opt/ocr/recognize.py"),
                input.toString(), output.toString()) : new ProcessBuilder(command, input.toString(), output.toString(), "-l", "Bengali", "--oem", "1", "--psm", "6",
                "-c", "tessedit_char_blacklist=ৰৱ", "-c", "tessedit_create_txt=1", "-c", "tessedit_create_tsv=1"))
                .directory(temp.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
            var env = builder.environment();
            String path = env.getOrDefault("PATH", "/usr/bin:/bin"), tessdata = env.get("TESSDATA_PREFIX");
            String systemRoot = env.get("SystemRoot");
            env.clear();
            if (systemRoot != null) env.put("SystemRoot", systemRoot);
            env.put("PYTHONDONTWRITEBYTECODE", "1");
            env.put("OPENBLAS_NUM_THREADS", "1");
            env.put("PATH", path);
            env.put("OMP_THREAD_LIMIT", "1");
            if (tessdata != null) env.put("TESSDATA_PREFIX", tessdata);
            process = builder.start();
            long seconds = Math.max(1, Math.min(45, TimeUnit.NANOSECONDS.toSeconds(deadline - System.nanoTime())));
            if (!process.waitFor(seconds, TimeUnit.SECONDS) || process.exitValue() != 0) throw new IOException("OCR did not complete");
            Path result = Path.of(output + (ORUS ? ".lines" : ".txt"));
            if (Files.size(result) > 120_000) throw new IOException("OCR output too large");
            if (ORUS) return decodeLines(Files.readString(result));
            String text = Files.readString(result).strip();
            try {
                return new Reading(text, meanWordConfidence(Path.of(output + ".tsv")));
            } catch (IOException ex) {
                return new Reading(text, null);
            }
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
            try (var files = Files.list(temp)) {
                for (Path file : files.toList()) Files.deleteIfExists(file);
            } finally {
                Files.deleteIfExists(temp);
            }
        }
    }

    private static Double meanWordConfidence(Path tsv) throws IOException {
        if (!Files.isRegularFile(tsv) || Files.size(tsv) > 2_000_000) return null;
        double sum = 0;
        int words = 0;
        try (var reader = Files.newBufferedReader(tsv)) {
            for (String line; (line = reader.readLine()) != null;) {
                if (!line.startsWith("5\t")) continue;
                String[] fields = line.split("\t", 12);
                if (fields.length != 12 || fields[11].isBlank()) continue;
                Double confidence = confidence(fields[10]);
                if (confidence == null) continue;
                sum += confidence;
                words++;
            }
        }
        return words == 0 ? null : Math.round(10 * sum / words) / 10.0;
    }

    static Double confidence(String value) {
        if (value == null) return null;
        try {
            double parsed = Double.parseDouble(value);
            return Double.isFinite(parsed) && parsed >= 0 && parsed <= 100 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
