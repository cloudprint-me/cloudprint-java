package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint build flavor. */
public enum BuildFlavor {
    @JsonProperty("standard") STANDARD,
    @JsonProperty("windows7-legacy") WINDOWS7_LEGACY
}
