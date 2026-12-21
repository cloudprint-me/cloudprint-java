package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;

/** CloudPrint onboarding status. */
public enum OnboardingStatus {
    @JsonProperty("provisioning") PROVISIONING,
    @JsonProperty("waiting_for_agent") WAITING_FOR_AGENT,
    @JsonProperty("ready") READY,
    @JsonProperty("failed") FAILED
}
