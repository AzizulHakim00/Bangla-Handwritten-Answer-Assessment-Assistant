package com.assessment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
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
                "fixture-key", "test-vision", "test-text");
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
}
