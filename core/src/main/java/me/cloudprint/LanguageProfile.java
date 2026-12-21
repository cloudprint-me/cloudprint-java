package me.cloudprint;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** RAW language capabilities reported by a printer. */
public record LanguageProfile(
        RawLanguage language,
        @Nullable String version,
        List<String> supportedCommands,
        @Nullable Integer maxBitmapWidthDots,
        @Nullable Integer maxBitmapHeightDots,
        List<String> compressionModes,
        @Nullable String codepage) {
    public LanguageProfile {
        Objects.requireNonNull(language);
        supportedCommands = List.copyOf(supportedCommands);
        compressionModes = List.copyOf(compressionModes);
    }
}
