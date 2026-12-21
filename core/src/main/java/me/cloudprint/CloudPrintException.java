package me.cloudprint;

import org.jspecify.annotations.Nullable;

/** Failure with sanitized diagnostics. The original request, response and causes are deliberately omitted. */
public sealed class CloudPrintException extends RuntimeException
        permits ApiException, InvalidResponseException, TransportException {
    private static final long serialVersionUID = 1L;
    private final @Nullable String requestId;

    CloudPrintException(String message, @Nullable String requestId) {
        super(message, null, false, true);
        this.requestId = requestId;
    }

    /** Correlation ID if available. */
    public @Nullable String requestId() {
        return requestId;
    }
}
