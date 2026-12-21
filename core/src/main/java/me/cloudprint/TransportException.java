package me.cloudprint;

import org.jspecify.annotations.Nullable;

/** I/O failure. The server may already have processed the operation. */
public final class TransportException extends CloudPrintException {
    private static final long serialVersionUID = 1L;

    TransportException(String message, @Nullable String requestId) {
        super(message, requestId);
    }
}
