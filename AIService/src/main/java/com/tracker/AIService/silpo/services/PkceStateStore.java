package com.tracker.AIService.silpo.services;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PkceStateStore {

    public record Entry(Long userId, String codeVerifier, String clientId, Instant expiresAt) {}

    private final Map<String, Entry> store = new ConcurrentHashMap<>();

    public void put(String state, Entry entry) {
        Instant now = Instant.now();
        store.values().removeIf(e -> e.expiresAt().isBefore(now));
        store.put(state, entry);
    }

    public Optional<Entry> consume(String state) {
        Entry e = store.remove(state);
        if (e == null || e.expiresAt().isBefore(Instant.now())) return Optional.empty();
        return Optional.of(e);
    }
}