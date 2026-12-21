package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint printer status. */
public enum PrinterStatus {
    @JsonProperty("online") ONLINE,
    @JsonProperty("offline") OFFLINE,
    @JsonProperty("unknown") UNKNOWN
}
