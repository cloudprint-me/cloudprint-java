package me.cloudprint;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** One-time link. Keep it private and pass it to the browser with the original fragment. */
public record IssuedInvitation(
        UUID agentEnrollmentId,
        Instant expiresAt,
        URI agentOnboardingUrl,
        InvitationStatus status) {
    public IssuedInvitation {
        Objects.requireNonNull(agentEnrollmentId);
        Objects.requireNonNull(expiresAt);
        Wire.checkInvitation(agentOnboardingUrl);
        if (status != InvitationStatus.PENDING) {
            throw new IllegalArgumentException("Expected a pending invitation");
        }
    }

    @Override
    public String toString() {
        return "IssuedInvitation[redacted]";
    }
}
