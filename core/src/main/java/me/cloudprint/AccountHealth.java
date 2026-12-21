package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Counts exclude revoked agents and their printers. */
public record AccountHealth(
        @JsonProperty(required = true) int agentCount,
        @JsonProperty(required = true) int onlineAgentCount,
        @JsonProperty(required = true) int printerCount,
        @JsonProperty(required = true) int onlinePrinterCount,
        @Nullable Instant lastSeenAt) {
}
