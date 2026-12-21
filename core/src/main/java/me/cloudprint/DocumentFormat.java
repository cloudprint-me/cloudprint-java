package me.cloudprint;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/** CloudPrint document format. */
public enum DocumentFormat {
    @JsonProperty("pdf") PDF,
    @JsonProperty("raw") RAW;

    static DocumentFormat forLanguage(@Nullable RawLanguage language) {
        return language == null ? PDF : RAW;
    }

    void validate(@Nullable RawLanguage language) {
        if (this != forLanguage(language)) {
            throw new IllegalArgumentException("Only RAW documents require a printer language");
        }
    }
}
