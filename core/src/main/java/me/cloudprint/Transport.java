package me.cloudprint;

import static me.cloudprint.Wire.JSON;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

final class Transport implements AutoCloseable {
    private static final String REQUEST_ID = "X-Request-Id";
    private static final String SAFE_ID = "[A-Za-z0-9._:-]{1,128}";
    private static final int MAX_JSON = 16 * 1024 * 1024;

    private final String origin;
    private final String audienceOrigin;
    private final HttpClient http;
    private final boolean owned;
    private final Duration timeout;
    private final Supplier<String> requestIds;
    private final ScheduledThreadPoolExecutor deadlines = new ScheduledThreadPoolExecutor(
            1, Thread.ofPlatform().daemon().name("cloudprint-deadline").factory());

    Transport(String origin, String audienceOrigin, @Nullable HttpClient client, Duration timeout,
              Supplier<String> requestIds) {
        this.origin = origin;
        this.audienceOrigin = audienceOrigin;
        this.timeout = timeout;
        this.requestIds = requestIds;
        owned = client == null;
        http = client == null ? HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build() : client;
        deadlines.setRemoveOnCancelPolicy(true);
    }

    String audience(String path) {
        return audienceOrigin + path;
    }

    HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(origin + path)).timeout(timeout);
    }

    <T> T json(HttpRequest.Builder request, Decoder<T> decoder) {
        return json(request, decoder, 200);
    }

    <T> T json(HttpRequest.Builder request, Decoder<T> decoder, int... success) {
        return send(request.header("Accept", "application/json"), (response, id) -> {
            try {
                if (Arrays.stream(success).noneMatch(code -> code == response.statusCode())) {
                    throw new InvalidResponseException(id);
                }
                byte[] bytes = response.body().readNBytes(MAX_JSON + 1);
                if (bytes.length > MAX_JSON) {
                    throw new InvalidResponseException(id);
                }
                JsonNode root = JSON.readTree(bytes);
                if (!root.isObject()) {
                    throw new InvalidResponseException(id);
                }
                return decoder.decode(root);
            } catch (RuntimeException invalid) {
                throw new InvalidResponseException(id);
            }
        });
    }

    void delete(HttpRequest.Builder request) {
        send(request.DELETE(), (response, id) -> {
            if (response.statusCode() != 204) {
                throw new InvalidResponseException(id);
            }
            return true;
        });
    }

    long download(HttpRequest.Builder request, OutputStream output) {
        return send(request, (response, id) -> {
            if (response.statusCode() != 200) {
                throw new InvalidResponseException(id);
            }
            return response.body().transferTo(output);
        });
    }

    private <T> T send(HttpRequest.Builder request, Reader<T> reader) {
        if (deadlines.isShutdown()) {
            throw new IllegalStateException("CloudPrint is closed");
        }
        String id = requestIds.get();
        if (!id.matches(SAFE_ID)) {
            throw new IllegalArgumentException("Invalid X-Request-Id");
        }
        var message = request.setHeader(REQUEST_ID, id).build();
        long start = System.nanoTime();
        try {
            var response = http.send(message, HttpResponse.BodyHandlers.ofInputStream());
            id = response.headers().firstValue(REQUEST_ID).filter(v -> v.matches(SAFE_ID)).orElse(id);
            try (InputStream body = response.body()) {
                // In JDK 21 the request timeout can end when response headers arrive.
                long remaining = timeout.toNanos() - (System.nanoTime() - start);
                var deadline = deadlines.schedule(() -> abort(body), remaining, TimeUnit.NANOSECONDS);
                try {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        throw error(response, id);
                    }
                    T result = reader.read(response, id);
                    if (System.nanoTime() - start >= timeout.toNanos()) {
                        throw new TransportException("CloudPrint response timed out", id);
                    }
                    return result;
                } finally {
                    deadline.cancel(false);
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new CancellationException("CloudPrint request interrupted");
        } catch (IOException failure) {
            if (Thread.currentThread().isInterrupted()) {
                throw new CancellationException("CloudPrint request interrupted");
            }
            throw new TransportException("CloudPrint I/O failed", id);
        }
    }

    private static void abort(InputStream body) {
        try {
            body.close();
        } catch (IOException ignored) {
            // The reader reports the failure on its own thread.
        }
    }

    private static ApiException error(HttpResponse<InputStream> response, String id) {
        String retry = response.headers().firstValue("Retry-After").filter(Transport::retryAfter).orElse(null);
        JsonNode data = JSON.nullNode();
        try {
            data = JSON.readTree(response.body().readNBytes(65536));
        } catch (IOException | RuntimeException ignored) {
            // Even proxies returning HTML or an empty body have useful status and headers.
        }
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("CloudPrint request interrupted");
        }
        return new ApiException(response.statusCode(), id, code(data.path("error")), code(data.path("error_code")), retry);
    }

    private static @Nullable String code(JsonNode node) {
        return node.isString() && node.stringValue().matches("[A-Za-z0-9_.-]{1,128}") ? node.stringValue() : null;
    }

    private static boolean retryAfter(String value) {
        if (value.matches("[0-9]{1,19}")) {
            return true;
        }
        try {
            ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME);
            return true;
        } catch (DateTimeParseException invalid) {
            return false;
        }
    }

    @Override
    public void close() {
        deadlines.shutdown();
        if (owned) {
            http.close();
        }
    }

    private interface Reader<T> {
        T read(HttpResponse<InputStream> response, String id) throws IOException;
    }
}
