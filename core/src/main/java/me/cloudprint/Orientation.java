package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint orientation. */
public enum Orientation {
    @JsonProperty("default") DEFAULT,
    @JsonProperty("portrait") PORTRAIT,
    @JsonProperty("landscape") LANDSCAPE
}
