package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint update status. */
public enum UpdateStatus {
    @JsonProperty("up_to_date") UP_TO_DATE,
    @JsonProperty("available") AVAILABLE,
    @JsonProperty("required") REQUIRED,
    @JsonProperty("unknown") UNKNOWN
}
