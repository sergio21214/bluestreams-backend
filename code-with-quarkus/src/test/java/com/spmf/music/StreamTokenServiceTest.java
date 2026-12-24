package com.spmf.music;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreamTokenServiceTest {

    @Test
    void issuesAndValidatesTokens() {
        StreamTokenService service = new StreamTokenService();
        service.secret = Optional.of("unit-test-secret");
        service.ttlSeconds = 600;
        service.required = false;
        service.publicBaseUrl = Optional.empty();

        StreamTokenService.IssuedToken token = service.issue(42L);

        assertTrue(token.path().startsWith("/music/stream/42?expires="));
        assertEquals(token.path(), token.url());
        assertEquals(600L, token.expiresIn());
        assertTrue(token.expiresAt() > 0);
        assertFalse(service.isRequired());

        String signature = service.sign(42L, token.expiresAt());
        assertTrue(service.validate(42L, token.expiresAt(), signature));
        assertFalse(service.validate(43L, token.expiresAt(), signature));
        assertFalse(service.validate(42L, token.expiresAt(), "wrong"));
        assertFalse(service.validate(42L, 1L, signature));
        assertFalse(service.validate(42L, token.expiresAt(), " "));
        assertFalse(service.validate(null, token.expiresAt(), signature));
        assertFalse(service.validate(42L, null, signature));
    }

    @Test
    void buildsPublicUrlAndFailsWithoutSecret() {
        StreamTokenService service = new StreamTokenService();
        service.secret = Optional.of("unit-test-secret");
        service.ttlSeconds = 1;
        service.required = true;
        service.publicBaseUrl = Optional.of("https://api.example.com/");

        StreamTokenService.IssuedToken token = service.issue(7L);
        String signature = service.sign(7L, token.expiresAt());

        assertEquals(30L, token.expiresIn());
        assertTrue(token.url().startsWith("https://api.example.com/music/stream/7?"));
        assertTrue(service.isRequired());

        service.secret = Optional.empty();
        assertThrows(IllegalStateException.class, () -> service.issue(7L));
        assertFalse(service.validate(7L, token.expiresAt(), signature));
    }
}
