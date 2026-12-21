package me.cloudprint;

import org.jspecify.annotations.Nullable;

/** Non-success HTTP status, including redirects. No untrusted error description is included. */
public final class ApiException extends CloudPrintException {
    private static final long serialVersionUID = 1L;
    private final int status;
    private final @Nullable String error;
    private final @Nullable String errorCode;
    private final @Nullable String retryAfter;

    ApiException(int status, String requestId, @Nullable String error, @Nullable String errorCode,
                 @Nullable String retryAfter) {
        super("CloudPrint returned HTTP " + status, requestId);
        this.status = status;
        this.error = error;
        this.errorCode = errorCode;
        this.retryAfter = retryAfter;
    }

    /** HTTP status code. */
    public int status() {
        return status;
    }

    /** Machine-readable error, including OAuth errors. */
    public @Nullable String error() {
        return error;
    }

    /** CloudPrint error_code, when present. */
    public @Nullable String errorCode() {
        return errorCode;
    }

    /** Retry-After header as delay seconds (including zero) or an HTTP date. */
    public @Nullable String retryAfter() {
        return retryAfter;
    }
}
