package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint account status. */
public enum AccountStatus {
    @JsonProperty("provisioning") PROVISIONING,
    @JsonProperty("active") ACTIVE,
    @JsonProperty("suspended") SUSPENDED,
    @JsonProperty("closed") CLOSED
}
