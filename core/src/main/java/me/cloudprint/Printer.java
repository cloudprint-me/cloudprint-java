package me.cloudprint;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A printer and its last known capabilities, endpoint and status evidence. */
public record Printer(
        UUID printerId,
        UUID agentId,
        String localIdentifier,
        String name,
        PrinterStatus status,
        @Nullable Instant lastSeenAt,
        @Nullable String agentName,
        @Nullable String agentHostname,
        @Nullable AgentStatus agentStatus,
        @Nullable Instant agentLastSeenAt,
        PrinterCapabilities capabilities,
        PrinterEndpoint endpoint,
        PrinterStatusEvidence statusEvidence) {
    public Printer {
        Objects.requireNonNull(printerId);
        Objects.requireNonNull(agentId);
        Objects.requireNonNull(localIdentifier);
        Objects.requireNonNull(name);
        Objects.requireNonNull(status);
        Objects.requireNonNull(capabilities);
        Objects.requireNonNull(endpoint);
        Objects.requireNonNull(statusEvidence);
    }

    @Override
    public String toString() {
        return "Printer[redacted]";
    }
}
