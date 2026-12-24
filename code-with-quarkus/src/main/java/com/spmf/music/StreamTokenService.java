package com.spmf.music;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

@ApplicationScoped
public class StreamTokenService {

    @ConfigProperty(name = "stream.signing.secret")
    Optional<String> secret;

    @ConfigProperty(name = "stream.signing.required", defaultValue = "false")
    boolean required;

    @ConfigProperty(name = "stream.signing.ttl-seconds", defaultValue = "21600")
    long ttlSeconds;

    @ConfigProperty(name = "stream.signing.public-base-url")
    Optional<String> publicBaseUrl;

    public record IssuedToken(
            String path,
            String url,
            long expiresAt,
            long expiresIn
    ) {
    }

    public boolean isRequired() {
        return required;
    }

    public IssuedToken issue(long mediaId) {
        if (secretValue().isBlank()) {
            throw new IllegalStateException("stream.signing.secret is not configured");
        }

        long ttl = Math.max(30L, ttlSeconds);
        long expiresAt = Instant.now().getEpochSecond() + ttl;
        String signature = sign(mediaId, expiresAt);
        String path = "/music/stream/" + mediaId
                + "?expires=" + expiresAt
                + "&signature=" + signature;

        String base = publicBaseUrlValue().trim();

        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }

        String url = base.isEmpty() ? path : base + path;

        return new IssuedToken(path, url, expiresAt, ttl);
    }

    public boolean validate(Long mediaId, Long expiresAt, String signature) {
        if (mediaId == null || expiresAt == null
                || signature == null || signature.isBlank()
                || secretValue().isBlank()) {
            return false;
        }

        if (expiresAt < Instant.now().getEpochSecond()) {
            return false;
        }

        String expected = sign(mediaId, expiresAt);

        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }

    String sign(long mediaId, long expiresAt) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(
                    new SecretKeySpec(
                            secretValue().getBytes(StandardCharsets.UTF_8),
                            "HmacSHA256"
                    )
            );
            byte[] digest = mac.doFinal(
                    (mediaId + ":" + expiresAt).getBytes(StandardCharsets.UTF_8)
            );
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Could not sign stream token", e);
        }
    }

    private String secretValue() {
        return secret.orElse("");
    }

    private String publicBaseUrlValue() {
        return publicBaseUrl.orElse("");
    }
}
