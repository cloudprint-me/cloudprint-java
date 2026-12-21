package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint print backend. */
public enum PrintBackend {
    @JsonProperty("cups") CUPS,
    @JsonProperty("windows_native") WINDOWS_NATIVE,
    @JsonProperty("simulate") SIMULATE
}
