package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Objects;

/** Developer Application usage for one calendar month. */
public record Usage(
        YearMonth period,
        Instant startsAt,
        Instant endsAt,
        @JsonProperty(required = true) long managedAccounts,
        @JsonProperty(required = true) long activeAgents,
        @JsonProperty(required = true) long printJobs) {
    public Usage {
        Objects.requireNonNull(period);
        Objects.requireNonNull(startsAt);
        Objects.requireNonNull(endsAt);
    }
}
