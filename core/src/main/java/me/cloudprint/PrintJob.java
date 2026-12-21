package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A point-in-time job snapshot. Printed means the job reached the OS print queue. */
public record PrintJob(
        UUID printJobId,
        UUID documentId,
        String documentMimeType,
        DocumentFormat documentFormat,
        @Nullable RawLanguage documentRawLanguage,
        UUID printerId,
        PrintJobStatus status,
        @JsonProperty(required = true) int copies,
        PrintIntent intent,
        ColorMode colorMode,
        DuplexMode duplexMode,
        @Nullable BigDecimal mediaWidthMm,
        @Nullable BigDecimal mediaHeightMm,
        @Nullable Integer dpi,
        ScaleMode scaleMode,
        Orientation orientation,
        @JsonProperty("offset_x_mm") BigDecimal offsetXMm,
        @JsonProperty("offset_y_mm") BigDecimal offsetYMm,
        BigDecimal marginTopMm,
        BigDecimal marginRightMm,
        BigDecimal marginBottomMm,
        BigDecimal marginLeftMm,
        Instant createdAt,
        @Nullable Instant reservedAt,
        @Nullable Instant startedAt,
        @Nullable Instant completedAt,
        @Nullable String failureReason) {
    public PrintJob {
        Objects.requireNonNull(printJobId);
        Objects.requireNonNull(documentId);
        Objects.requireNonNull(documentMimeType);
        documentFormat.validate(documentRawLanguage);
        Objects.requireNonNull(printerId);
        Objects.requireNonNull(status);
        Objects.requireNonNull(intent);
        Objects.requireNonNull(colorMode);
        Objects.requireNonNull(duplexMode);
        Objects.requireNonNull(scaleMode);
        Objects.requireNonNull(orientation);
        Objects.requireNonNull(offsetXMm);
        Objects.requireNonNull(offsetYMm);
        Objects.requireNonNull(marginTopMm);
        Objects.requireNonNull(marginRightMm);
        Objects.requireNonNull(marginBottomMm);
        Objects.requireNonNull(marginLeftMm);
        Objects.requireNonNull(createdAt);
    }

    @Override
    public String toString() {
        return "PrintJob[redacted]";
    }
}
