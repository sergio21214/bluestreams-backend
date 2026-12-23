package com.spmf.auth;

import jakarta.enterprise.context.ApplicationScoped;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@ApplicationScoped
public class LoginThrottleService {

    public static final int MAX_ATTEMPTS = 5;
    private static final Duration WINDOW = Duration.ofMinutes(5);

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    public boolean isBlocked(String username) {
        String key = key(username);
        Attempt attempt = attempts.get(key);

        if (attempt == null) {
            return false;
        }

        if (expired(attempt)) {
            attempts.remove(key);
            return false;
        }

        return attempt.failures() >= MAX_ATTEMPTS;
    }

    public long retryAfterSeconds(String username) {
        String key = key(username);
        Attempt attempt = attempts.get(key);

        if (attempt == null || expired(attempt)) {
            return 0L;
        }

        long elapsed = Duration.between(
                attempt.windowStart(),
                Instant.now()
        ).toSeconds();

        return Math.max(1L, WINDOW.toSeconds() - elapsed);
    }

    public void recordFailure(String username) {
        String key = key(username);
        Instant now = Instant.now();

        attempts.compute(key, (ignored, current) -> {
            if (current == null || expired(current, now)) {
                return new Attempt(1, now);
            }

            return new Attempt(current.failures() + 1, current.windowStart());
        });
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    public void clear() {
        attempts.clear();
    }

    private boolean expired(Attempt attempt) {
        return expired(attempt, Instant.now());
    }

    private boolean expired(Attempt attempt, Instant now) {
        return Duration.between(attempt.windowStart(), now)
                .compareTo(WINDOW) >= 0;
    }

    private String key(String username) {
        return username == null
                ? ""
                : username.trim().toLowerCase(Locale.ROOT);
    }

    private record Attempt(int failures, Instant windowStart) {
    }
}
