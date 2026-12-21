package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Receipt for a multipart upload. Persist the document ID for subsequent prints. */
public record UploadedDocument(
        UUID documentId,
        String originalFilename,
        String mimeType,
        DocumentFormat documentFormat,
        @Nullable RawLanguage documentRawLanguage,
        @JsonProperty(required = true) long sizeBytes) {
    public UploadedDocument {
        Objects.requireNonNull(documentId);
        Objects.requireNonNull(originalFilename);
        Objects.requireNonNull(mimeType);
        documentFormat.validate(documentRawLanguage);
    }

    @Override
    public String toString() {
        return "UploadedDocument[redacted]";
    }
}
