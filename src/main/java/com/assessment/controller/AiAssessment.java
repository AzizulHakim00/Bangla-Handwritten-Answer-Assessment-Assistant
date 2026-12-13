package com.assessment.controller;

import com.assessment.service.DocumentService;
import com.assessment.service.GroqClient;
import com.assessment.service.Marks;
import com.assessment.service.OcrWorker;
import com.assessment.service.ReportService;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;

@Component
public class AiAssessment {
    private static final int MAX_TEXT = 30_000;
    private static final String UNREADABLE = "[অপাঠ্য]";
    private final GroqClient groq;
    private final DocumentService documents;

    public AiAssessment(GroqClient groq, DocumentService documents) {
        this.groq = groq;
        this.documents = documents;
    }

    boolean enabled() { return groq.enabled(); }
    String version() { return enabled() ? "groq-v1:" + groq.visionModel() + ":" + groq.textModel() : OcrWorker.MODEL; }

    Map<String, Object> readPage(Map<String, Object> script, int page, Object digest) {
        var blocks = read(script, List.of(ScriptTranscription.pageRegion(page)), digest);
        return Map.of("page", page, "text", joined(blocks), "blocks", blocks.stream().map(block -> Map.of(
                "text", block.text(), "source", block.source(), "uncertain", block.uncertain())).toList(),
            "status", blocks.isEmpty() ? "MANUAL_REVIEW" : "NEEDS_REVIEW", "modelVersion", groq.visionModel());
    }

    Map<String, Object> readRegions(Map<String, Object> script, List<Map<String, Object>> regions, Object digest) {
        return extraction(read(script, regions, digest), false);
    }

    private List<Block> read(Map<String, Object> script, List<Map<String, Object>> regions, Object digest) {
        var checkedScript = new LinkedHashMap<>(script);
        checkedScript.put("sha256", digest);
        var blocks = new ArrayList<Block>();
        boolean retried = false;
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(110).toNanos();
        try {
            for (var region : regions) {
                if (System.nanoTime() >= deadline) throw new GroqClient.Unavailable(0);
                int page = ((Number) region.get("page")).intValue();
                BufferedImage image = DocumentService.crop(documents.page(checkedScript, page), region);
                var detected = scan(image);
                if (detected.isEmpty()) blocks.add(new Block(UNREADABLE, region, true));
                for (var line : detected) {
                    var source = absoluteRegion(region, line.box());
                    String text = line.text();
                    boolean uncertain = line.uncertain();
                    if (uncertain && !retried && System.nanoTime() < deadline) {
                        retried = true;
                        var retry = scan(DocumentService.crop(image, line.box()));
                        String retryText = retry.stream().map(Line::text).reduce((a, b) -> a + "\n" + b).orElse("");
                        if (!retryText.isBlank() && retry.stream().noneMatch(Line::uncertain)) {
                            text = retryText;
                            // A conflicting reading stays flagged for a human decision.
                            uncertain = !line.text().equals(UNREADABLE) && !line.text().equals(retryText);
                        }
                    }
                    blocks.add(new Block(text, source, uncertain));
                }
            }
        } catch (IOException | ResponseStatusException ex) {
            throw new GroqClient.Unavailable(0);
        }
        return blocks;
    }

    private List<Line> scan(BufferedImage image) throws IOException {
        var response = groq.vision("""
            Transcribe handwritten Bangla literally, in reading order. Keep question numbers and line breaks.
            Copy only visible words. Use [অপাঠ্য] for unclear text and set uncertain true. Never fill in missing words.
            Group neighboring lines into short blocks, splitting at question headings or unreadable lines.
            Give each block a tight rectangle relative to this image, from 0 to 1 with top-left origin.
            Return {"blocks":[{"text":"...","x":0.1,"y":0.2,"width":0.7,"height":0.08,"uncertain":false}]}.
            """, imageUrl(image));
        JsonNode rows = response.path("blocks");
        if (!rows.isArray() || rows.size() > 80) throw new GroqClient.Unavailable(0);
        var lines = new ArrayList<Line>();
        for (JsonNode row : rows) {
            String text = row.path("text").asText("").strip();
            if (text.isBlank() || text.length() > 1500 || !row.path("uncertain").isBoolean()) throw new GroqClient.Unavailable(0);
            Map<String, Object> box = new LinkedHashMap<>();
            for (String coordinate : List.of("x", "y", "width", "height")) {
                if (!row.path(coordinate).isNumber()) throw new GroqClient.Unavailable(0);
                box.put(coordinate, row.path(coordinate).doubleValue());
            }
            try { DocumentService.crop(image, box); }
            catch (IllegalArgumentException | ResponseStatusException ex) { throw new GroqClient.Unavailable(0); }
            lines.add(new Line(text, box, row.path("uncertain").asBoolean() || text.contains(UNREADABLE)));
        }
        return lines;
    }

    private record Line(String text, Map<String, Object> box, boolean uncertain) {}
    private record Block(String text, Map<String, Object> source, boolean uncertain) {}

    private static String joined(List<Block> blocks) {
        String text = String.join("\n", blocks.stream().map(Block::text).toList());
        if (text.length() > MAX_TEXT) throw new GroqClient.Unavailable(0);
        return text;
    }

    private static String imageUrl(BufferedImage image) throws IOException {
        double scale = Math.min(1, 1600.0 / Math.max(image.getWidth(), image.getHeight()));
        var sized = new BufferedImage(Math.max(1, (int) (image.getWidth() * scale)),
            Math.max(1, (int) (image.getHeight() * scale)), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = sized.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(image, 0, 0, sized.getWidth(), sized.getHeight(), java.awt.Color.WHITE, null);
        graphics.dispose();
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(sized, "jpg", bytes);
        return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private static Map<String, Object> absoluteRegion(Map<String, Object> outer, Map<String, Object> box) {
        double width = number(outer, "width"), height = number(outer, "height");
        return Map.of("page", outer.get("page"), "x", number(outer, "x") + width * number(box, "x"),
            "y", number(outer, "y") + height * number(box, "y"), "width", width * number(box, "width"),
            "height", height * number(box, "height"));
    }

    private static double number(Map<String, Object> map, String key) { return ((Number) map.get(key)).doubleValue(); }

    private static Map<String, Object> extraction(List<Block> blocks, boolean incomplete) {
        String text = joined(blocks);
        var spans = new ArrayList<Map<String, Object>>();
        int start = 0;
        for (var block : blocks) {
            int end = start + block.text().length();
            spans.add(Map.of("start", start, "end", end, "source", block.source()));
            start = end + 1;
        }
        boolean uncertain = incomplete || blocks.stream().anyMatch(Block::uncertain);
        return Map.of("candidate", text, "sourceSpans", spans, "uncertain", uncertain,
            "status", text.isBlank() || uncertain ? "MANUAL_REVIEW" : "NEEDS_REVIEW",
            "message", uncertain ? "Check unreadable text or unmapped fragments against the original." : OcrWorker.MANUAL);
    }

    @SuppressWarnings("unchecked")
    private static List<Block> pageBlocks(Map<String, Object> page) {
        // Mongo stores these JSON blocks as maps after a worker restart.
        var result = new ArrayList<Block>();
        if (page.get("blocks") instanceof List<?> rows) for (var raw : rows) {
            if (raw instanceof Map<?, ?> row) result.add(new Block(row.get("text").toString(),
                (Map<String, Object>) row.get("source"), Boolean.TRUE.equals(row.get("uncertain"))));
        }
        return result;
    }

    List<Integer> group(List<Map<String, Object>> pages, List<Map<String, Object>> answers) {
        var hints = new ArrayList<Map<String, Object>>();
        var candidates = new TreeSet<Integer>();
        for (var answer : answers) {
            int question = ((Number) answer.get("question")).intValue();
            candidates.add(question);
            hints.add(Map.of("question", question, "description", Objects.toString(answer.get("description"), "")));
        }
        var regions = new ArrayList<Map<String, Object>>();
        var headings = new ArrayList<List<Integer>>();
        int size = hints.toString().length();
        for (var page : pages) for (var block : pageBlocks(page)) {
            String text = block.text();
            String excerpt = text.substring(0, Math.min(110, text.length()));
            headings.add(ScriptTranscription.explicitQuestionNumbers(text));
            regions.add(Map.of("id", regions.size(), "page", page.get("page"), "text", excerpt));
            size += excerpt.length() + 32;
        }
        if (regions.isEmpty()) return List.of();
        if (candidates.size() == 1 && answers.size() == 1) return Collections.nCopies(regions.size(), candidates.first());
        if (size > 8500 || regions.size() > 150) throw new GroqClient.Unavailable(0);
        var response = groq.text("""
            Route ordered handwriting blocks to the provided exam questions. Keep continuation blocks with their preceding answer.
            A student can answer in any order. Use explicit question headings where present. A numbered list is not a question heading.
            Return {"assignments":[{"id":0,"question":2}]} with exactly one entry per input block.
            Use question 0 for clearly unrelated text and question -1 for ambiguous answer text. Never invent questions or blocks.
            """, Map.of("questions", hints, "blocks", regions));
        var rows = response.path("assignments");
        if (!rows.isArray() || rows.size() != regions.size()) throw new GroqClient.Unavailable(0);
        var result = new ArrayList<>(Collections.nCopies(regions.size(), -2));
        for (var row : rows) {
            if (!row.path("question").isIntegralNumber() || !row.path("question").canConvertToInt()) throw new GroqClient.Unavailable(0);
            int id = integer(row.path("id")), question = row.path("question").intValue();
            if (id < 0 || id >= result.size() || result.get(id) != -2 || question < -1 || question > 0 && !candidates.contains(question))
                throw new GroqClient.Unavailable(0);
            var explicit = headings.get(id);
            result.set(id, explicit.isEmpty() || explicit.equals(List.of(question)) ? question : -1);
        }
        return result;
    }

    Map<String, Object> groupedAnswer(List<Map<String, Object>> pages, List<?> grouping, int question) {
        var blocks = new ArrayList<Block>();
        int offset = 0;
        boolean incomplete = false;
        for (var page : pages) {
            var rows = pageBlocks(page);
            if (rows.isEmpty()) incomplete = true;
            for (var block : rows) {
                int assigned = offset < grouping.size() ? ((Number) grouping.get(offset)).intValue() : -1;
                if (assigned == question) blocks.add(block);
                if (assigned == -1) incomplete = true;
                offset++;
            }
        }
        return extraction(blocks, incomplete);
    }

    private static int integer(JsonNode node) {
        return node.isIntegralNumber() && node.canConvertToInt() ? node.intValue() : -1;
    }

    Map<String, Object> suggest(Map<String, Object> answer, Map<?, ?> extraction, boolean unavailable) {
        String saved = Objects.toString(answer.get("ocr"), "");
        String candidate = Objects.toString(extraction.get("candidate"), "");
        String text = saved.isBlank() ? candidate : saved;
        var criteria = answer.get("criteria") instanceof List<?> list ? list : List.of();
        var rows = new ArrayList<Map<String, Object>>();
        var rubric = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < criteria.size(); i++) {
            var criterion = (Map<?, ?>) criteria.get(i);
            var label = Objects.toString(criterion.get("text"), "");
            rows.add(new LinkedHashMap<>(Map.of("criterion", i + 1, "label", label, "status", "ABSTAINED",
                "rationale", "No verifiable rubric evidence. Review the original answer.")));
            rubric.add(Map.of("criterion", i + 1, "description", label,
                "hint", Objects.toString(criterion.get("hint"), ""), "maximum", Marks.value(criterion, "marks")));
        }
        if (!unavailable && !text.isBlank() && !criteria.isEmpty() && text.length() + rubric.toString().length() <= 8500
            && (!saved.isBlank() || !Boolean.TRUE.equals(extraction.get("uncertain")))) {
            var proposed = groq.text("""
                Apply the supplied rubric to a Bangla student answer. Consider meaning and negation. Follow the rubric and cap each mark at its maximum.
                For each suggested criterion, give partial credit only when justified. Quote one exact, continuous excerpt of the answer and explain briefly in Bangla.
                Omit criteria without supporting evidence and never fill in missing text. Do not repeat a criterion.
                Return {"criteria":[{"criterion":1,"score":2.5,"quote":"...","reason":"..."}]}.
                """, Map.of("answer", text, "question", Objects.toString(answer.get("description"), ""), "rubric", rubric));
            applySuggestions(rows, criteria, proposed.path("criteria"), extraction, candidate, text);
        }
        boolean any = rows.stream().anyMatch(row -> row.containsKey("score"));
        return Map.of("id", "SUG-" + UUID.randomUUID(), "answerId", Objects.toString(answer.get("id"), "legacy"),
            "rubricVersion", Objects.toString(answer.get("rubricVersion"), "legacy"), "modelVersion", "groq-rubric-v1:" + groq.textModel(),
            "createdAt", Instant.now().toString(), "basisSha256", ReportService.hex(text.getBytes(StandardCharsets.UTF_8)),
            "status", any ? "ADVISORY" : "ABSTAINED", "provisional", saved.isBlank(), "criteria", rows);
    }

    private static void applySuggestions(List<Map<String, Object>> rows, List<?> criteria, JsonNode suggestions,
        Map<?, ?> extraction, String candidate, String text) {
        if (!suggestions.isArray() || suggestions.size() > criteria.size()) return;
        var used = new HashSet<Integer>();
        for (var suggestion : suggestions) {
            int index = integer(suggestion.path("criterion")) - 1;
            if (index < 0 || index >= rows.size() || !used.add(index)) return;
        }
        for (var suggestion : suggestions) {
            int index = integer(suggestion.path("criterion")) - 1;
            String quote = suggestion.path("quote").asText("");
            String reason = suggestion.path("reason").asText("");
            if (quote.isBlank() || quote.length() > 1000 || reason.isBlank() || reason.length() > 500
                || quote.contains(UNREADABLE) || !suggestion.path("score").isNumber()) continue;
            int start = text.indexOf(quote), offset = candidate.indexOf(quote);
            if (start < 0 || offset < 0 || candidate.indexOf(quote, offset + 1) >= 0 || text.indexOf(quote, start + 1) >= 0) continue;
            if (Suggestions.uncertainContext(text, start, start + quote.length())) continue;
            Map<?, ?> source = sourceSpan(extraction, offset, offset + quote.length());
            if (source == null) continue;
            try {
                var marks = Marks.validate(suggestion.path("score").decimalValue(),
                    Marks.value((Map<?, ?>) criteria.get(index), "marks"), "Invalid AI score");
                rows.get(index).putAll(Map.of("status", "SUGGESTED", "score", marks, "evidence", quote,
                    "start", start, "end", start + quote.length(), "source", source, "rationale", reason));
            } catch (ResponseStatusException ex) {
                // Invalid scores stay blank for the marker.
            }
        }
    }

    private static Map<?, ?> sourceSpan(Map<?, ?> extraction, int start, int end) {
        if (extraction.get("sourceSpans") instanceof List<?> spans) for (var raw : spans) {
            var span = (Map<?, ?>) raw;
            if (((Number) span.get("start")).intValue() <= start && ((Number) span.get("end")).intValue() >= end
                && span.get("source") instanceof Map<?, ?> source) return source;
        }
        return null;
    }
}
