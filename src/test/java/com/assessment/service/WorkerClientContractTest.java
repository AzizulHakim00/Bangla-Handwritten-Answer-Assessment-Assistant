package com.assessment.service;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorkerClientContractTest {
    private HttpServer server;

    @AfterEach void stop() {
        if (server != null) server.stop(0);
    }

    private WorkerClient responding(String engine, String body) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ocr", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                exchange.getResponseHeaders().set(NativeOcr.ENGINE, engine);
                var bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        return new WorkerClient("http://127.0.0.1:" + server.getAddress().getPort(), "synthetic-private-worker-token-for-test");
    }

    @Test void rejectsAResponseFromAnotherEngine() throws IOException {
        var client = responding("another-engine", "untrusted draft");
        assertThrows(IOException.class, () -> client.recognize(new byte[0], "image/png", 1, Map.of(), 3));
    }

    @Test void retainsTheExpectedEnginesUnverifiedText() throws IOException {
        var wire = NativeOcr.ORUS ? "90\t0\t0\t1\t1\tবাংলা\n" : "বাংলা";
        var client = responding(OcrWorker.MODEL, wire);
        assertEquals("বাংলা", client.recognize(new byte[0], "image/png", 1, Map.of(), 3).text());
    }

    @Test void rejectsOversizedOutput() throws IOException {
        var client = responding(OcrWorker.MODEL, "x".repeat(120001));
        assertThrows(IOException.class, () -> client.recognize(new byte[0], "image/png", 1, Map.of(), 3));
    }
}
