package me.cloudprint;

import java.io.OutputStream;

/** Public installer operations. Requests carry no CloudPrint credentials. */
public final class Downloads {
    private static final String BASE = "/agent-download-api/v1";
    private final Transport transport;

    Downloads(Transport transport) {
        this.transport = transport;
    }

    /** Fetches the public release catalog. */
    public Call<ReleaseCatalog> releases() {
        return new Call<>(() -> transport.json(transport.request(BASE + "/releases"),
                Decoder.model(ReleaseCatalog.class)));
    }

    /**
     * Streams an installer to a caller-owned output and returns its byte count.
     * Discard partial output on failure. Verify the catalog SHA-256 before use.
     */
    public Call<Long> download(String filename, OutputStream output) {
        if (!filename.matches("[A-Za-z0-9][A-Za-z0-9_+. -]*")) {
            throw new IllegalArgumentException("Expected an installer filename");
        }
        return new Call<>(() -> transport.download(
                transport.request(BASE + "/installers/" + Wire.encode(filename)), output));
    }
}
