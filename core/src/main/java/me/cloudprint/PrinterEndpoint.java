package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/** Operating system print configuration. */
public record PrinterEndpoint(
        @JsonProperty(required = true) boolean systemPrintAvailable,
        @JsonProperty(required = true) boolean rawPassthroughAvailable,
        @Nullable ConfigurationIssue configurationIssue,
        @Nullable String os,
        @Nullable String driverName,
        @Nullable String portName,
        @Nullable String printProcessor,
        @Nullable String dataType,
        @Nullable String connectionType,
        @Nullable String defaultMediaProfileId,
        @Nullable MediaProfile defaultMediaProfile) {
}
