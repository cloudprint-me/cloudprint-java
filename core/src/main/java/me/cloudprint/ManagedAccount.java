package me.cloudprint;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A managed relationship. Only creation and exact replay can return a secret onboarding URL. Reads include health. */
public record ManagedAccount(
        UUID relationshipId,
        UUID developerAccountId,
        UUID cloudprintAccountId,
        String externalCustomerId,
        String name,
        UUID applicationId,
        @Nullable UUID installationId,
        @Nullable UUID agentEnrollmentId,
        @Nullable Instant agentOnboardingExpiresAt,
        @Nullable URI agentOnboardingUrl,
        OnboardingStatus onboardingStatus,
        AccountStatus status,
        Instant createdAt,
        Instant updatedAt,
        @Nullable AccountHealth health) {
    public ManagedAccount {
        Objects.requireNonNull(relationshipId);
        Objects.requireNonNull(developerAccountId);
        Objects.requireNonNull(cloudprintAccountId);
        Objects.requireNonNull(externalCustomerId);
        Objects.requireNonNull(name);
        Objects.requireNonNull(applicationId);
        if (agentOnboardingUrl != null) {
            Wire.checkInvitation(agentOnboardingUrl);
        }
        Objects.requireNonNull(onboardingStatus);
        Objects.requireNonNull(status);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(updatedAt);
    }

    /** Requires an active relationship, an online agent and an online printer. */
    public boolean isReadyToPrint() {
        return status == AccountStatus.ACTIVE && health != null
                && health.onlineAgentCount() > 0 && health.onlinePrinterCount() > 0;
    }

    @Override
    public String toString() {
        return "ManagedAccount[redacted]";
    }
}
