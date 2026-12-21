package me.cloudprint;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Status of one enrollment. A claim alone does not establish printer availability. */
public record Invitation(
        UUID agentEnrollmentId,
        String name,
        InvitationStatus status,
        Instant expiresAt,
        Instant createdAt,
        @Nullable UUID agentId,
        @Nullable Instant claimedAt,
        @Nullable Instant revokedAt) {
    public Invitation {
        Objects.requireNonNull(agentEnrollmentId);
        Objects.requireNonNull(name);
        Objects.requireNonNull(status);
        Objects.requireNonNull(expiresAt);
        Objects.requireNonNull(createdAt);
    }

    @Override
    public String toString() {
        return "Invitation[redacted]";
    }
}
