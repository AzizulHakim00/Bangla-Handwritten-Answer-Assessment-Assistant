package com.assessment.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

final class NativeOcr {
    static final String CONFIDENCE_HEADER = "X-OCR-Confidence";
    record Reading(String text, Double confidence) {}

    private NativeOcr() {}

    static Reading read(String command, BufferedImage image, long deadline)
        throws IOException, InterruptedException {
        Path temp = Files.createTempDirectory("answer-ocr-");
        Process process = null;
        try {
            Path input = temp.resolve("input.png"), output = temp.resolve("result");
            ImageIO.write(image, "png", input.toFile());
            var builder = new ProcessBuilder(command, input.toString(), output.toString(), "-l", "Bengali", "--oem", "1", "--psm", "6",
                "-c", "tessedit_char_blacklist=ৰৱ", "-c", "tessedit_create_txt=1", "-c", "tessedit_create_tsv=1")
                .directory(temp.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
            var env = builder.environment();
            String path = env.getOrDefault("PATH", "/usr/bin:/bin"), tessdata = env.get("TESSDATA_PREFIX");
            env.clear();
            env.put("PATH", path);
            env.put("OMP_THREAD_LIMIT", "1");
            if (tessdata != null) env.put("TESSDATA_PREFIX", tessdata);
            process = builder.start();
            long seconds = Math.max(1, Math.min(45, TimeUnit.NANOSECONDS.toSeconds(deadline - System.nanoTime())));
            if (!process.waitFor(seconds, TimeUnit.SECONDS) || process.exitValue() != 0) throw new IOException("OCR did not complete");
            Path result = Path.of(output + ".txt");
            if (Files.size(result) > 120_000) throw new IOException("OCR output too large");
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
