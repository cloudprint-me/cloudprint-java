package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint agent status. */
public enum AgentStatus {
    @JsonProperty("online") ONLINE,
    @JsonProperty("offline") OFFLINE,
    @JsonProperty("revoked") REVOKED
}
