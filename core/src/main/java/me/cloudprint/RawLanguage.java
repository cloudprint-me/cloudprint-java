package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint raw language. */
public enum RawLanguage {
    @JsonProperty("tspl") TSPL,
    @JsonProperty("zpl") ZPL,
    @JsonProperty("cpcl") CPCL,
    @JsonProperty("escpos") ESCPOS
}
