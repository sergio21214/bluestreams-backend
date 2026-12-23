package com.spmf.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginThrottleServiceTest {

    private final LoginThrottleService throttle =
            new LoginThrottleService();

    @Test
    void blocksAfterRepeatedFailuresAndResetsOnSuccess() {
        assertFalse(throttle.isBlocked("Alice"));
        assertTrue(throttle.retryAfterSeconds("alice") >= 0);

        for (int attempt = 0; attempt < LoginThrottleService.MAX_ATTEMPTS; attempt++) {
            throttle.recordFailure("Alice");
        }

        assertTrue(throttle.isBlocked("alice"));
        assertTrue(throttle.retryAfterSeconds("ALICE") > 0);

        throttle.recordSuccess("alice");

        assertFalse(throttle.isBlocked("alice"));
    }

    @Test
    void handlesMissingUsernamesAndClear() {
        throttle.recordFailure(null);

        assertFalse(throttle.isBlocked(""));
        assertTrue(throttle.retryAfterSeconds(null) >= 0);

        for (int attempt = 0; attempt < LoginThrottleService.MAX_ATTEMPTS; attempt++) {
            throttle.recordFailure(null);
        }

        assertTrue(throttle.isBlocked(null));

        throttle.clear();

        assertFalse(throttle.isBlocked(null));
    }
}
