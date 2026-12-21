package me.cloudprint;

/** The API returned an unreadable, incomplete or inconsistent successful response. */
public final class InvalidResponseException extends CloudPrintException {
    private static final long serialVersionUID = 1L;

    InvalidResponseException() {
        super("Repeated pagination cursor", null);
    }

    InvalidResponseException(String requestId) {
        super("Invalid CloudPrint response", requestId);
    }
}
