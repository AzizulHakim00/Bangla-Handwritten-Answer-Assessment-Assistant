package com.assessment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class PracticePackTest {
    private final ObjectMapper json = new ObjectMapper();

    static Stream<Arguments> counts() {
        return IntStream.rangeClosed(1, 5).boxed().flatMap(q ->
            IntStream.rangeClosed(1, 5).mapToObj(s -> Arguments.of(q, s)));
    }

    private ObjectNode fixture(int questions, int students) {
        var data = json.createObjectNode().put("title", "বিজ্ঞান অনুশীলন");
        var items = data.putArray("questions");
        for (int q = 1; q <= questions; q++)
            items.addObject().put("prompt", "প্রশ্ন " + q + " ব্যাখ্যা করো।").put("key", "উত্তর " + q + " আলো এবং পানি প্রয়োজন।");
        var rows = data.putArray("students");
        for (int s = 1; s <= students; s++) {
            var row = rows.addArray();
            for (int q = 1; q <= questions; q++) row.add("শিক্ষার্থী " + s + " প্রশ্ন " + q + " এর উত্তর: গাছ আলো দিয়ে খাদ্য তৈরি করে।");
        }
        return data;
    }

    @ParameterizedTest(name = "{0} questions, {1} students")
    @MethodSource("counts")
    void allSupportedCountsKeepMappingsAndProduceReadableArchives(int questions, int students) throws Exception {
        var input = fixture(questions, students);
        var pack = PracticePack.parse(input, questions, students);
        assertEquals(questions, pack.questions().size());
        assertEquals(students, pack.students().size());
        var expectedNumbers = IntStream.rangeClosed(1, questions).boxed().toList();
        for (int s = 0; s < students; s++) {
            var answers = pack.students().get(s).answers();
            assertEquals(expectedNumbers, answers.stream().map(PracticePack.Answer::question).sorted().toList());
            if (questions > 1) assertNotEquals(expectedNumbers, answers.stream().map(PracticePack.Answer::question).toList());
            for (var answer : answers)
                assertEquals(input.path("students").get(s).get(answer.question() - 1).asText(), answer.text());
        }
        byte[] bytes = PracticePdf.zip(pack);
        var names = new HashSet<String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                assertTrue(names.add(entry.getName()), "Duplicate ZIP entry");
                byte[] content = zip.readAllBytes();
                if (entry.getName().endsWith(".pdf")) {
                    try (var pdf = Loader.loadPDF(content)) {
                        assertFalse(pdf.isEncrypted());
                        assertTrue(pdf.getNumberOfPages() > 0);
                        var image = new PDFRenderer(pdf).renderImage(0, .15f);
                        assertTrue(image.getWidth() > 0);
                        if (questions == 5 && students == 5 && entry.getName().equals("Student_01.pdf")) {
                            Path evidence = Path.of("target/practice-pack-evidence");
                            Files.createDirectories(evidence);
                            ImageIO.write(new PDFRenderer(pdf).renderImage(0, 1), "png", evidence.resolve("student-5x5.png").toFile());
                        }
                    }
                } else {
                    assertEquals("ground_truth.json", entry.getName());
                    assertEquals(json.valueToTree(pack), json.readTree(content));
                }
            }
        }
        assertEquals(students + 3, names.size());
    }

    @Test void rejectsUnsupportedCountsAndMissingAnswers() {
        for (int count : new int[] {0, 6}) {
            assertThrows(IllegalArgumentException.class, () -> PracticePack.parse(fixture(1, 1), count, 1));
            assertThrows(IllegalArgumentException.class, () -> PracticePack.parse(fixture(1, 1), 1, count));
        }
        assertThrows(IllegalArgumentException.class, () -> PracticePack.parse(fixture(2, 1), 2, 2));
    }

    @Test void rejectsDuplicateQuestionsAndIdenticalStudentScripts() {
        var duplicateQuestions = fixture(2, 1);
        ((ObjectNode) duplicateQuestions.path("questions").get(1)).put("prompt", duplicateQuestions.path("questions").get(0).path("prompt").asText());
        assertThrows(IllegalArgumentException.class, () -> PracticePack.parse(duplicateQuestions, 2, 1));
        var duplicateStudents = fixture(1, 2);
        ((com.fasterxml.jackson.databind.node.ArrayNode) duplicateStudents.path("students")).set(1, duplicateStudents.path("students").get(0));
        assertThrows(IllegalArgumentException.class, () -> PracticePack.parse(duplicateStudents, 1, 2));
    }

    @Test void rejectsNonBanglaAndControlCharacters() {
        var input = fixture(1, 1).put("title", "English only");
        assertThrows(IllegalArgumentException.class, () -> PracticePack.parse(input, 1, 1));
        input.put("title", "বাংলা\u0000");
        assertThrows(IllegalArgumentException.class, () -> PracticePack.parse(input, 1, 1));
    }
}
