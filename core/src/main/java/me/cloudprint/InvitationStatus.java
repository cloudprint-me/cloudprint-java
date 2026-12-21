package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint invitation status. */
public enum InvitationStatus {
    @JsonProperty("pending") PENDING,
    @JsonProperty("claimed") CLAIMED,
    @JsonProperty("expired") EXPIRED,
    @JsonProperty("revoked") REVOKED
}
