package com.assessment.service;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;

class LocalReadingTest {
    @Test void engineSelectionNeverSilentlyAcceptsAnUnknownEngine() {
        assertFalse(NativeOcr.usesOrus(null));
        assertFalse(NativeOcr.usesOrus(""));
        assertFalse(NativeOcr.usesOrus("tesseract"));
        assertTrue(NativeOcr.usesOrus("orus"));
        assertThrows(IllegalArgumentException.class, () -> NativeOcr.usesOrus("oruss"));
    }
    @Test void preservesLinesAndBounds() throws IOException {
        var result = NativeOcr.decodeLines("93\t0\t0\t1\t0.4\tবাংলা\n65\t0\t0.5\t1\t1\tABC\n");
        assertEquals("বাংলা\nABC", result.text());
        assertEquals(79.0, result.confidence());
        assertEquals(2, result.lines().size());
        assertNull(NativeOcr.decodeLines("").confidence());
    }
    @Test void initializationPreservesExistingKey(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws IOException {
        var key = dir.resolve("key");
        PrivateData.writeNewSecret(key, new byte[]{1, 2});
        PrivateData.writeNewSecret(key, new byte[]{3, 4});
        assertArrayEquals(new byte[]{1, 2}, java.nio.file.Files.readAllBytes(key));
    }
    @Test void rejectsMalformedLines() {
        for (var data : new String[]{"NaN\t0\t0\t1\t1\tx", "75\t0\t0\t2\t1\tx",
            "95\t1\t0\t0\t1\tx", "bad", "50\t0\t0\t1\t1\t "})
            assertThrows(IOException.class, () -> NativeOcr.decodeLines(data));
    }
}
