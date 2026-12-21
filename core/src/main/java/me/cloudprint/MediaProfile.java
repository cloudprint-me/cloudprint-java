package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Default printer settings for a media profile. */
public record MediaProfile(
        BigDecimal widthMm,
        BigDecimal heightMm,
        @JsonProperty(required = true) int dpi,
        Orientation orientation,
        @Nullable String feedType,
        @Nullable Integer darkness,
        @Nullable Integer speed) {
    public MediaProfile {
        Objects.requireNonNull(widthMm);
        Objects.requireNonNull(heightMm);
        Objects.requireNonNull(orientation);
    }
}
