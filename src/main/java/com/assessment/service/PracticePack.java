package com.assessment.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public record PracticePack(String title, List<Question> questions, List<Student> students) {
    private static final Pattern BANGLA_LETTER = Pattern.compile("[\\u0985-\\u09B9\\u09CE\\u09DC-\\u09DF\\u09F0-\\u09F1]");

    public record Question(int number, String prompt, String key) {}
    public record Answer(int question, String text) {}
    public record Student(String id, List<Answer> answers) {}

    public static Map<String, Object> responseSchema(int questions, int students) {
        var string = Map.of("type", "string");
        var question = object(Map.of("prompt", string, "key", string));
        return object(Map.of("title", string, "questions", arraySchema(question, questions),
            "students", arraySchema(arraySchema(string, questions), students)));
    }

    private static Map<String, Object> object(Map<String, ?> fields) {
        return Map.of("type", "object", "properties", fields, "required", List.copyOf(fields.keySet()),
            "additionalProperties", false);
    }

    private static Map<String, Object> arraySchema(Map<String, ?> items, int size) {
        return Map.of("type", "array", "items", items, "minItems", size, "maxItems", size);
    }

    public static PracticePack parse(JsonNode data, int questionCount, int studentCount) {
        var title = bangla(data.path("title"), 100);
        var questionRows = array(data.path("questions"), questionCount);
        var questions = new ArrayList<Question>();
        for (var item : questionRows) {
            var prompt = bangla(item.path("prompt"), 180);
            if (questions.stream().anyMatch(q -> q.prompt().equals(prompt))) throw invalid();
            questions.add(new Question(questions.size() + 1, prompt, bangla(item.path("key"), 380)));
        }

        var rows = array(data.path("students"), studentCount);
        var orders = new ArrayList<List<Integer>>();
        permute(questionCount, new ArrayList<>(), orders);
        if (questionCount > 1) orders.removeFirst();
        Collections.shuffle(orders);

        var students = new ArrayList<Student>();
        var previousTexts = new ArrayList<List<String>>();
        for (var row : rows) {
            var texts = array(row, questionCount).stream().map(value -> bangla(value, 320)).toList();
            if (previousTexts.contains(texts)) throw invalid();
            previousTexts.add(texts);
            var answers = orders.get(students.size() % orders.size()).stream()
                .map(index -> new Answer(index + 1, texts.get(index))).toList();
            students.add(new Student("SAMPLE-%02d".formatted(students.size() + 1), answers));
        }
        return new PracticePack(title, List.copyOf(questions), List.copyOf(students));
    }

    private static void permute(int count, List<Integer> prefix, List<List<Integer>> orders) {
        if (prefix.size() == count) {
            orders.add(List.copyOf(prefix));
            return;
        }
        for (int i = 0; i < count; i++) {
            if (prefix.contains(i)) continue;
            prefix.add(i);
            permute(count, prefix, orders);
            prefix.removeLast();
        }
    }

    private static List<JsonNode> array(JsonNode value, int count) {
        if (count < 1 || count > 5 || !value.isArray() || value.size() != count) throw invalid();
        var result = new ArrayList<JsonNode>();
        value.forEach(result::add);
        return result;
    }

    private static String bangla(JsonNode value, int maximum) {
        if (!value.isTextual() || value.asText().length() > maximum) throw invalid();
        String text = value.asText().strip().replaceAll("[\\r\\n\\t ]+", " ");
        if (!BANGLA_LETTER.matcher(text).find() || text.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        return text;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("The generated Bangla practice pack was incomplete.");
    }
}
