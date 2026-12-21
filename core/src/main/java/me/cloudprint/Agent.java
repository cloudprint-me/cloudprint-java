package me.cloudprint;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A connected computer and its update policy. */
public record Agent(
        UUID agentId,
        String name,
        AgentStatus status,
        @Nullable String agentInstanceId,
        @Nullable String hostname,
        @Nullable String version,
        BuildFlavor buildFlavor,
        AgentUpdate update,
        @Nullable Instant lastSeenAt) {
    public Agent {
        Objects.requireNonNull(agentId);
        Objects.requireNonNull(name);
        Objects.requireNonNull(status);
        Objects.requireNonNull(buildFlavor);
        Objects.requireNonNull(update);
    }

    @Override
    public String toString() {
        return "Agent[redacted]";
    }
}
