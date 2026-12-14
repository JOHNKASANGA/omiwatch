package org.omiwatch.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Secret token for the CSV export (EXPORT_TOKEN). Blank = export switched off.
 *
 * @param token shared secret passed as ?token=... ; at least 16 characters to count as set.
 */
@ConfigurationProperties(prefix = "omiwatch.export")
public record ExportProperties(String token) {

    static final int MIN_LENGTH = 16;

    /** True when a long-enough, non-blank token is configured (spaces do not count). */
    public boolean isEnabled() {
        return token != null && token.strip().length() >= MIN_LENGTH;
    }

    /** Constant-time comparison against the configured token (surrounding spaces ignored). */
    public boolean matches(String given) {
        if (!isEnabled() || given == null) {
            return false;
        }
        return MessageDigest.isEqual(token.strip().getBytes(StandardCharsets.UTF_8),
                given.getBytes(StandardCharsets.UTF_8));
    }

    /** Hides the token in logs. */
    @Override
    public String toString() {
        return "ExportProperties[token=***]";
    }
}
