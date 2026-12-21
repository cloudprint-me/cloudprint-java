package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint scale mode. */
public enum ScaleMode {
    @JsonProperty("none") NONE,
    @JsonProperty("fit") FIT
}
