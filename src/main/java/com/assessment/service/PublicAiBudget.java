package com.assessment.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Small, process-wide request budgets for the opt-in public assistant. */
public class PublicAiBudget {
    private record Window(Instant expires, int used) {}
    private final Map<String, Window> requests = new HashMap<>();
    private final Map<String, Window> packs = new HashMap<>();

    public synchronized boolean request(String address) {
        return take(requests, address, Duration.ofMinutes(1), 6, Duration.ofMinutes(1), 36);
    }

    public synchronized boolean pack(String address) {
        return take(packs, address, Duration.ofMinutes(10), 2, Duration.ofHours(1), 12);
    }

    private static boolean take(Map<String, Window> windows, String address, Duration perClient, int clientLimit,
                                Duration period, int globalLimit) {
        var now = Instant.now();
        windows.values().removeIf(window -> !window.expires().isAfter(now));
        var global = windows.get("global");
        String clientKey = "client:" + address;
        var client = windows.get(clientKey);
        if ((global != null && global.used() >= globalLimit) || (client != null && client.used() >= clientLimit))
            return false;
        windows.put("global", increment(global, now.plus(period)));
        windows.put(clientKey, increment(client, now.plus(perClient)));
        return true;
    }

    private static Window increment(Window previous, Instant expires) {
        return previous == null ? new Window(expires, 1) : new Window(previous.expires(), previous.used() + 1);
    }
}
