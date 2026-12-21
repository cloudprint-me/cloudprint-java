package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Catalog entry. Use the filename for downloads and verify the checksum before installation. */
public record Installer(
        String filename,
        Platform platform,
        String architecture,
        String format,
        @JsonProperty(required = true) long sizeBytes,
        String sha256,
        @Nullable Boolean supportsBrowserLaunch,
        @Nullable Boolean compatibilityAlias,
        URI downloadUrl) {
    public Installer {
        Objects.requireNonNull(filename);
        Objects.requireNonNull(platform);
        Objects.requireNonNull(architecture);
        Objects.requireNonNull(format);
        Objects.requireNonNull(sha256);
        Objects.requireNonNull(downloadUrl);
    }
}
