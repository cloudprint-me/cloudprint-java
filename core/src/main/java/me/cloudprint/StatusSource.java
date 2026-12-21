package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint status source. */
public enum StatusSource {
    @JsonProperty("unknown") UNKNOWN,
    @JsonProperty("configured") CONFIGURED,
    @JsonProperty("cups_ipp") CUPS_IPP,
    @JsonProperty("windows_spooler") WINDOWS_SPOOLER
}
