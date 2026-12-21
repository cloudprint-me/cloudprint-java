package me.cloudprint;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A computer connected to a managed account. */
public record ManagedAgent(
        UUID agentId,
        String name,
        AgentStatus status,
        @Nullable String agentInstanceId,
        @Nullable String hostname,
        @Nullable String version,
        @Nullable Instant lastSeenAt,
        @Nullable Instant createdAt,
        @Nullable Instant revokedAt) {
    public ManagedAgent {
        Objects.requireNonNull(agentId);
        Objects.requireNonNull(name);
        Objects.requireNonNull(status);
    }

    @Override
    public String toString() {
        return "ManagedAgent[redacted]";
    }
}
