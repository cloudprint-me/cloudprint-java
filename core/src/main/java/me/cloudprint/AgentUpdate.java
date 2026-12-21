package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Update status reported for a computer. */
public record AgentUpdate(
        UpdateStatus status,
        @Nullable String currentVersion,
        @Nullable String latestVersion,
        @Nullable String latestUpdateVersion,
        @Nullable String latestCommit,
        @Nullable String minimumSupportedVersion,
        String channel,
        @JsonProperty(required = true) boolean required) {
    public AgentUpdate {
        Objects.requireNonNull(status);
        Objects.requireNonNull(channel);
    }
}
