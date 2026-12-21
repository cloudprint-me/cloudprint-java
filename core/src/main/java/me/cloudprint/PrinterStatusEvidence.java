package me.cloudprint;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Last system observations, which may be incomplete. */
public record PrinterStatusEvidence(
        StatusSource source,
        List<StatusReason> reasons,
        @Nullable Boolean acceptingJobs,
        @Nullable Integer queuedJobs) {
    public PrinterStatusEvidence {
        Objects.requireNonNull(source);
        reasons = List.copyOf(reasons);
    }
}
