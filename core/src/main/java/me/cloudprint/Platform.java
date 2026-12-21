package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint platform. */
public enum Platform {
    @JsonProperty("macos") MACOS,
    @JsonProperty("windows") WINDOWS,
    @JsonProperty("windows7") WINDOWS7,
    @JsonProperty("linux") LINUX
}
