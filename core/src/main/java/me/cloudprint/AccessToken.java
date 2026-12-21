package me.cloudprint;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Sensitive short-lived credentials. The account and installation identifiers are populated
 * only for installation tokens. Never log, serialize or expose this object to the browser.
 */
public record AccessToken(String value, Instant expiresAt, Set<Permission> permissions,
                          @Nullable UUID installationId, @Nullable UUID accountId) {
    public AccessToken {
        permissions = Set.copyOf(permissions);
    }

    @Override
    public String toString() {
        return "AccessToken[redacted]";
    }
}
