package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Supported settings and RAW profiles. */
public record PrinterCapabilities(
        PrintBackend backend,
        List<LanguageProfile> languageProfiles,
        @JsonProperty(required = true) boolean supportsCustomMedia,
        @JsonProperty(required = true) boolean supportsOrientation,
        @JsonProperty(required = true) boolean supportsCopies,
        @JsonProperty(required = true) boolean supportsDuplex,
        @JsonProperty(required = true) boolean supportsColor,
        @JsonProperty(required = true) boolean supportsScaling,
        @JsonProperty(required = true) boolean supportsOffsets,
        @JsonProperty(required = true) boolean supportsPrintableArea,
        List<Integer> supportedDpi,
        List<MediaSize> supportedMediaSizes,
        List<String> supportedFeedTypes,
        @Nullable Integer darknessMin,
        @Nullable Integer darknessMax,
        @Nullable Integer speedMin,
        @Nullable Integer speedMax) {
    public PrinterCapabilities {
        Objects.requireNonNull(backend);
        languageProfiles = List.copyOf(languageProfiles);
        supportedDpi = List.copyOf(supportedDpi);
        supportedMediaSizes = List.copyOf(supportedMediaSizes);
        supportedFeedTypes = List.copyOf(supportedFeedTypes);
    }
}
