package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint configuration issue. */
public enum ConfigurationIssue {
    @JsonProperty("interactive_output_port") INTERACTIVE_OUTPUT_PORT
}
