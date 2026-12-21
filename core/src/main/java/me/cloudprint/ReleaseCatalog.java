package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Public releases, including any compatibility aliases. */
public record ReleaseCatalog(
        @JsonProperty(required = true) boolean available,
        @Nullable String channel,
        List<Release> releases,
        @Nullable String unavailableReason) {
    public ReleaseCatalog {
        releases = List.copyOf(releases);
    }
}
