package me.cloudprint;

import java.math.BigDecimal;
import java.util.Objects;

/** Media dimensions in millimetres. */
public record MediaSize(
        BigDecimal widthMm,
        BigDecimal heightMm) {
    public MediaSize {
        Objects.requireNonNull(widthMm);
        Objects.requireNonNull(heightMm);
    }
}
