package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint color mode. */
public enum ColorMode {
    @JsonProperty("default") DEFAULT,
    @JsonProperty("monochrome") MONOCHROME,
    @JsonProperty("color") COLOR
}
