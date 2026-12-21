package me.cloudprint;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Available installers for one version and channel. */
public record Release(
        String version,
        String channel,
        @Nullable Instant publishedAt,
        List<Installer> installers) {
    public Release {
        Objects.requireNonNull(version);
        Objects.requireNonNull(channel);
        installers = List.copyOf(installers);
    }
}
