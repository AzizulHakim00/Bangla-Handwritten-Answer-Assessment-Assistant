package com.assessment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;

class GroqClientTest {
    @Test void sendsImageWithServerKeyAndHonorsQuotaRetryAfter() throws Exception {
        var received = new AtomicReference<String>();
        var authorization = new AtomicReference<String>();
        var stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/chat", exchange -> {
            try (exchange) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                if (!received.compareAndSet(null, request)) {
                    exchange.getResponseHeaders().set("Retry-After", "17");
                    exchange.sendResponseHeaders(429, -1);
                    return;
                }
                byte[] body = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"{\\\"blocks\\\":[]}\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        stub.start();
        try {
            var api = new GroqClient(URI.create("http://127.0.0.1:" + stub.getAddress().getPort() + "/chat"),
                List.of("fixture-key"), "test-vision", "test-text");
            assertTrue(api.vision("Read page", "data:image/jpeg;base64,fixture").path("blocks").isArray());
            assertEquals("Bearer fixture-key", authorization.get());
            var body = new ObjectMapper().readTree(received.get());
            assertEquals("test-vision", body.path("model").asText());
            assertEquals("json_object", body.at("/response_format/type").asText());
            assertTrue(body.at("/messages/1/content/0/text").asText().contains("JSON object"));
            assertEquals("data:image/jpeg;base64,fixture", body.at("/messages/1/content/1/image_url/url").asText());
            assertEquals(17, assertThrows(GroqClient.Unavailable.class, () -> api.text("Group answers", Map.of())).retrySeconds());
        } finally {
            stub.stop(0);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "200, 200, 1, -1",
        "401, 200, 2, -1",
        "403, 200, 2, -1",
        "408, 200, 2, -1",
        "429, 200, 2, -1",
        "503, 200, 2, -1",
        "400, 200, 1, 0",
        "429, 429, 2, 17",
        "429, 401, 2, 30"
    })
    void fallsBackOnProviderFailures(int primaryStatus, int fallbackStatus, int count, int expectedRetry) throws Exception {
        var authorizations = new ConcurrentLinkedQueue<String>();
        var payloads = new ConcurrentLinkedQueue<String>();
        var stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/chat", exchange -> {
            try (exchange) {
                String authorization = exchange.getRequestHeaders().getFirst("Authorization");
                authorizations.add(authorization);
                payloads.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                boolean primary = "Bearer primary-fixture".equals(authorization);
                int status = primary ? primaryStatus : fallbackStatus;
                if (status != 200) {
                    exchange.getResponseHeaders().set("Retry-After", primary ? "30" : "17");
                    exchange.sendResponseHeaders(status, -1);
                    return;
                }
                byte[] response = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"{\\\"score\\\":2}\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        stub.start();
        try {
            var api = new GroqClient(URI.create("http://127.0.0.1:" + stub.getAddress().getPort() + "/chat"),
                List.of("primary-fixture", "fallback-fixture"), "test-vision", "test-text");
            if (expectedRetry < 0) {
                assertEquals(2, api.text("Score the sample", Map.of()).path("score").asInt());
            } else {
                assertEquals(expectedRetry, assertThrows(GroqClient.Unavailable.class,
                    () -> api.text("Score the sample", Map.of())).retrySeconds());
            }
            assertEquals(count == 1 ? List.of("Bearer primary-fixture")
                : List.of("Bearer primary-fixture", "Bearer fallback-fixture"), List.copyOf(authorizations));
            assertEquals(1, payloads.stream().distinct().count());
        } finally {
            stub.stop(0);
        }
    }
}
