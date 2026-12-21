package me.cloudprint;

import static java.net.http.HttpRequest.BodyPublishers;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Owns all streams opened during one upload, including a possible 401 replay. */
final class Multipart implements AutoCloseable {
    interface Source {
        InputStream open() throws IOException;
    }

    private final Source source;
    private final List<InputStream> streams = new ArrayList<>();
    private boolean closed;

    Multipart(Source source) {
        this.source = source;
    }

    HttpRequest.Builder upload(HttpRequest.Builder request, String name, @Nullable RawLanguage language, long size) {
        var file = BodyPublishers.ofInputStream(this::open);
        if (size > 0) {
            file = BodyPublishers.fromPublisher(file, size);
        }
        String boundary = "CloudPrint-" + UUID.randomUUID();
        String type = language == null ? "application/pdf" : "application/octet-stream";
        String start = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + name + "\"\r\nContent-Type: " + type + "\r\n\r\n";
        String fields = part(boundary, "document_format", language == null ? "pdf" : "raw");
        if (language != null) {
            fields += part(boundary, "document_raw_language", language.name().toLowerCase(Locale.ROOT));
        }
        String end = fields + "\r\n--" + boundary + "--\r\n";
        return request.header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(BodyPublishers.concat(BodyPublishers.ofString(start), file, BodyPublishers.ofString(end)));
    }

    private @Nullable InputStream open() {
        InputStream input;
        try {
            input = source.open();
        } catch (IOException | RuntimeException failure) {
            // ofInputStream treats null as a failed subscription. Never expose a file path or supplier error.
            return null;
        }
        if (input == null) {
            return null;
        }
        synchronized (streams) {
            if (!closed) {
                streams.add(input);
                return new FilterInputStream(input) {
                    @Override
                    public void close() throws IOException {
                        synchronized (streams) {
                            if (!streams.remove(in)) {
                                return;
                            }
                        }
                        super.close();
                    }
                };
            }
        }
        // Cancellation may finish while the supplier is still opening a stream.
        closeStream(input);
        return null;
    }

    @Override
    public void close() {
        // The JDK closes at EOF but can abandon a subscription before EOF on cancellation.
        List<InputStream> remaining;
        synchronized (streams) {
            closed = true;
            remaining = List.copyOf(streams);
            streams.clear();
        }
        remaining.forEach(Multipart::closeStream);
    }

    private static void closeStream(InputStream stream) {
        try {
            stream.close();
        } catch (IOException | RuntimeException ignored) {
            // Preserve the original HTTP outcome.
        }
    }

    private static String part(String boundary, String name, String value) {
        return "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value;
    }
}
