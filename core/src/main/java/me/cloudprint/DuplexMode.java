package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint duplex mode. */
public enum DuplexMode {
    @JsonProperty("default") DEFAULT,
    @JsonProperty("simplex") SIMPLEX,
    @JsonProperty("duplex_long_edge") DUPLEX_LONG_EDGE,
    @JsonProperty("duplex_short_edge") DUPLEX_SHORT_EDGE
}
