package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint print job status. */
public enum PrintJobStatus {
    @JsonProperty("pending") PENDING,
    @JsonProperty("reserved") RESERVED,
    @JsonProperty("printing") PRINTING,
    @JsonProperty("printed") PRINTED,
    @JsonProperty("failed") FAILED,
    @JsonProperty("cancelled") CANCELLED;

    /** No more status transitions are expected. */
    public boolean isTerminal() {
        return this == PRINTED || this == FAILED || this == CANCELLED;
    }
}
