package com.assessment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;

public final class PracticePdf {
    private static final int WIDTH = 992, HEIGHT = 1403, LEFT = 94, LINE = 48, FIRST = 220, BOTTOM = 1280;
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 21);
    private static final Color TEXT = new Color(29, 41, 63);
    private static final Color[] INKS = {new Color(24, 45, 117), new Color(33, 62, 112),
        new Color(48, 38, 112), new Color(15, 64, 101), new Color(27, 36, 72)};

    private PracticePdf() {}

    public static byte[] questions(PracticePack pack, boolean answerKey) throws IOException {
        var entries = pack.questions().stream().map(question -> new Entry(
            "Q" + question.number() + "  /  5 marks",
            answerKey ? List.of(question.prompt(), question.key()) : List.of(question.prompt()))).toList();
        return render(pack.title(), answerKey ? "TEACHER ANSWER KEY" : "QUESTION PAPER", entries, -1);
    }

    public static byte[] student(PracticePack pack, int index) throws IOException {
        var student = pack.students().get(index);
        var entries = student.answers().stream()
            .map(answer -> new Entry("উত্তর " + (char) ('০' + answer.question()) + "।", List.of(answer.text()))).toList();
        return render(pack.title(), student.id() + "  /  STUDENT ANSWER SCRIPT", entries, index);
    }

    public static byte[] zip(PracticePack pack) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            entry(zip, "Bangla_Question_Set.pdf", questions(pack, false));
            entry(zip, "Teacher_Answer_Key.pdf", questions(pack, true));
            for (int i = 0; i < pack.students().size(); i++)
                entry(zip, "Student_%02d.pdf".formatted(i + 1), student(pack, i));
            entry(zip, "ground_truth.json", new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsBytes(pack));
        }
        return buffer.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private record Entry(String label, List<String> paragraphs) {}

    private static byte[] render(String title, String subtitle, List<Entry> entries, int candidate) throws IOException {
        float size = candidate < 0 ? 28 : 29 + candidate % 3;
        Font font = BengaliFont.FACE.deriveFont(size);
        var random = new Random(candidate + 73L);
        var output = new ByteArrayOutputStream();
        try (var document = new PDDocument()) {
            int number = 1, onPage = 0;
            Sheet sheet = new Sheet(title, subtitle, number, candidate >= 0);
            try {
                for (var entry : entries) {
                    var text = sheet.wrap(entry.paragraphs(), font);
                    int needed = 58 + text.size() * LINE;
                    if (sheet.y + needed > BOTTOM || (candidate >= 0 && onPage == 3)) {
                        sheet.save(document);
                        sheet.close();
                        sheet = new Sheet(title, subtitle, ++number, candidate >= 0);
                        onPage = 0;
                    }
                    sheet.write(entry.label(), text, candidate, random);
                    onPage++;
                }
                sheet.save(document);
                document.save(output);
            } finally {
                sheet.close();
            }
        }
        return output.toByteArray();
    }

    private static final class BengaliFont {
        private static final Font FACE = load();
        private static Font load() {
            try (var input = PracticePdf.class.getResourceAsStream("/fonts/Galada-Regular.ttf")) {
                if (input == null) throw new IOException("Missing Bangla font");
                return Font.createFont(Font.TRUETYPE_FONT, input);
            } catch (IOException | FontFormatException e) {
                throw new IllegalStateException("Bangla PDF font could not be loaded", e);
            }
        }
    }

    private static final class Sheet implements AutoCloseable {
        private final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        private final Graphics2D pen = image.createGraphics();
        private int y = FIRST;

        Sheet(String title, String subtitle, int number, boolean student) {
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            pen.setColor(student ? new Color(255, 253, 244) : Color.WHITE);
            pen.fillRect(0, 0, WIDTH, HEIGHT);
            if (student) {
                pen.setColor(new Color(218, 227, 241));
                for (int y = FIRST + 7; y < BOTTOM + 20; y += LINE) pen.drawLine(66, y, WIDTH - 62, y);
                pen.setColor(new Color(226, 135, 135));
                pen.drawLine(75, FIRST - 33, 75, BOTTOM + 22);
            }
            pen.setColor(TEXT);
            pen.setFont(LABEL.deriveFont(16f));
            pen.drawString(subtitle, LEFT, 74);
            var headline = new TextLayout(title, BengaliFont.FACE.deriveFont(32f), pen.getFontRenderContext());
            if (headline.getAdvance() > WIDTH - LEFT - 76) {
                float fit = 32 * (WIDTH - LEFT - 76) / headline.getAdvance();
                headline = new TextLayout(title, BengaliFont.FACE.deriveFont(fit), pen.getFontRenderContext());
            }
            headline.draw(pen, LEFT, 128);
            pen.setFont(LABEL.deriveFont(Font.PLAIN, 15f));
            pen.drawString(student ? "Synthetic handwriting-style OCR fixture" : "Synthetic practice assessment  /  5 marks per question", LEFT, 167);
            pen.drawString("Page " + number, LEFT, HEIGHT - 57);
        }

        List<TextLayout> wrap(List<String> paragraphs, Font font) {
            var result = new ArrayList<TextLayout>();
            float width = WIDTH - LEFT - 86;
            var context = pen.getFontRenderContext();
            for (String paragraph : paragraphs) {
                String line = "";
                TextLayout layout = null;
                for (String word : paragraph.split(" +")) {
                    String candidate = line.isEmpty() ? word : line + " " + word;
                    var next = new TextLayout(candidate, font, context);
                    if (layout != null && next.getAdvance() > width) {
                        result.add(layout);
                        candidate = word;
                        next = new TextLayout(word, font, context);
                    }
                    if (next.getAdvance() > width)
                        next = new TextLayout(candidate, font.deriveFont(font.getSize2D() * width / next.getAdvance()), context);
                    line = candidate;
                    layout = next;
                }
                if (layout != null) result.add(layout);
            }
            return result;
        }

        void write(String label, List<TextLayout> lines, int candidate, Random random) {
            pen.setColor(candidate < 0 ? TEXT : INKS[candidate]);
            if (candidate < 0) {
                pen.setFont(LABEL);
                pen.drawString(label, LEFT, y);
            } else {
                var heading = new TextLayout(label, BengaliFont.FACE.deriveFont(25f), pen.getFontRenderContext());
                heading.draw(pen, LEFT, y);
            }
            for (var line : lines) {
                y += LINE;
                var transform = pen.getTransform();
                int x = LEFT + (candidate < 0 ? 0 : random.nextInt(9));
                if (candidate >= 0) pen.rotate((random.nextDouble() - .5) * .007, x, y);
                line.draw(pen, x, y);
                pen.setTransform(transform);
            }
            y += candidate < 0 ? 58 : LINE;
        }

        void save(PDDocument document) throws IOException {
            var page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (var content = new PDPageContentStream(document, page)) {
                content.drawImage(JPEGFactory.createFromImage(document, image, .92f), 0, 0,
                    PDRectangle.A4.getWidth(), PDRectangle.A4.getHeight());
            }
        }

        @Override public void close() { pen.dispose(); image.flush(); }
    }
}
