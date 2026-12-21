package me.cloudprint;

import static java.net.http.HttpRequest.BodyPublishers;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** Shared, thread-safe Print API for an account, installation or supplied bearer token. */
public abstract sealed class PrintClient {
    private static final String JOBS = "/api/v1/print-jobs";
    private final Transport transport;

    private PrintClient(Transport transport) {
        this.transport = transport;
    }

    /** Resolves the current API identity. */
    public Call<AccountContext> me() {
        return new Call<>(() -> authorized(transport.request("/api/v1/me"), (request, token) ->
                transport.json(request, Decoder.model(AccountContext.class)
                        .requiring(identity -> token == null || identity.matches(token)))));
    }

    /** Iterates over all computers, fetching pages on demand. */
    public Pager<Agent> allAgents() {
        return new Pager<>(50, this::agents);
    }

    /** Fetches the first page of agents. */
    public Call<Page<Agent>> agents() {
        return agents(50, null);
    }

    /** Fetches up to 100 agents. */
    public Call<Page<Agent>> agents(int limit, @Nullable String cursor) {
        return get("/api/v1/agents" + Wire.page(limit, cursor), Decoder.page("agents", Agent.class));
    }

    /** Iterates over all printers, fetching pages on demand. */
    public Pager<Printer> allPrinters() {
        return new Pager<>(100, this::printers);
    }

    /** Fetches the first page of printers. */
    public Call<Page<Printer>> printers() {
        return printers(100, null);
    }

    /** Fetches up to 100 printers. */
    public Call<Page<Printer>> printers(int limit, @Nullable String cursor) {
        return get("/api/v1/printers" + Wire.page(limit, cursor), Decoder.page("printers", Printer.class));
    }

    /** Iterates over all print jobs, fetching pages on demand. */
    public Pager<PrintJob> allJobs() {
        return new Pager<>(20, this::jobs);
    }

    /** Fetches the first page of jobs. */
    public Call<Page<PrintJob>> jobs() {
        return jobs(20, null);
    }

    /** Fetches up to 100 jobs. */
    public Call<Page<PrintJob>> jobs(int limit, @Nullable String cursor) {
        return get(JOBS + Wire.page(limit, cursor), Decoder.page("print_jobs", PrintJob.class));
    }

    /** Gets a fresh status snapshot. */
    public Call<PrintJob> job(UUID printJobId) {
        return get(JOBS + "/" + printJobId,
                Decoder.model(PrintJob.class).requiring(job -> printJobId.equals(job.printJobId())));
    }

    /** Submits one print with server defaults. Save and reuse the key for an exact retry. */
    public Call<PrintJob> print(UUID printerId, Document document, String idempotencyKey) {
        return print(printerId, document, idempotencyKey, PrintOptions.builder().build());
    }

    /** Submits one print. A new intentional print requires a new key. */
    public Call<PrintJob> print(UUID printerId, Document document, String idempotencyKey, PrintOptions options) {
        Wire.key(idempotencyKey, 128);
        return new Call<>(() -> {
            var body = new LinkedHashMap<String, Object>();
            body.put("printer_id", printerId);
            document.apply(body);
            options.apply(body);
            var request = transport.request(JOBS + document.route())
                    .header("Content-Type", "application/json").header("Idempotency-Key", idempotencyKey)
                    .POST(BodyPublishers.ofByteArray(Wire.JSON.writeValueAsBytes(body)));
            return send(request, Decoder.model(PrintJob.class).requiring(job ->
                    printerId.equals(job.printerId()) && document.matches(job)), 201);
        });
    }

    /** Streams a PDF using multipart. */
    public Call<UploadedDocument> upload(Path file) {
        return upload(file, null);
    }

    /** Streams a PDF or RAW file. Keep the file unchanged until completion. */
    public Call<UploadedDocument> upload(Path file, @Nullable RawLanguage language) {
        String name = Document.filename(Document.basename(file));
        return new Call<>(() -> {
            try {
                return upload(name, language, () -> Files.newInputStream(file), Files.size(file));
            } catch (IOException invalid) {
                throw new TransportException("Cannot open the upload file", null);
            }
        });
    }

    /**
     * Streams multipart data. Supply a fresh stream positioned at byte zero on each invocation,
     * including on a retry after 401. The SDK closes each supplied stream.
     */
    public Call<UploadedDocument> upload(String filename, Supplier<InputStream> source, @Nullable RawLanguage language) {
        String name = Document.filename(filename);
        return new Call<>(() -> upload(name, language, source::get, -1));
    }

    private UploadedDocument upload(String name, @Nullable RawLanguage language, Multipart.Source source, long size) {
        try (var body = new Multipart(source)) {
            var request = body.upload(transport.request("/api/v1/documents"), name, language, size);
            return send(request, Decoder.model(UploadedDocument.class)
                    .requiring(receipt -> receipt.documentRawLanguage() == language), 201);
        }
    }

    private <T> Call<T> get(String path, Decoder<T> decoder) {
        return new Call<>(() -> send(transport.request(path), decoder, 200));
    }

    private <T> T send(HttpRequest.Builder request, Decoder<T> decoder, int success) {
        return authorized(request, (message, token) -> transport.json(message, decoder, success));
    }

    abstract <T> T authorized(HttpRequest.Builder request,
                              BiFunction<HttpRequest.Builder, @Nullable AccessToken, T> exchange);

    static final class Bearer extends PrintClient {
        private final String value;

        Bearer(Transport transport, String value) {
            super(transport);
            this.value = Wire.bearer(value);
        }

        @Override
        <T> T authorized(HttpRequest.Builder request, BiFunction<HttpRequest.Builder, @Nullable AccessToken, T> exchange) {
            return exchange.apply(request.setHeader("Authorization", "Bearer " + value), null);
        }
    }

    /** Account or installation credentials with coordinated token renewal. */
    public static final class Renewable extends PrintClient {
        private final Tokens tokens;

        Renewable(Transport transport, Tokens tokens) {
            super(transport);
            this.tokens = tokens;
        }

        /** Obtains a cached or freshly issued token. Print operations do this automatically. */
        public Call<AccessToken> accessToken() {
            return new Call<>(tokens::get);
        }

        @Override
        <T> T authorized(HttpRequest.Builder request, BiFunction<HttpRequest.Builder, @Nullable AccessToken, T> exchange) {
            for (int attempt = 0; ; attempt++) {
                var token = tokens.get();
                try {
                    var message = request.copy().setHeader("Authorization", "Bearer " + token.value());
                    return exchange.apply(message, token);
                } catch (ApiException failure) {
                    if (failure.status() != 401) {
                        throw failure;
                    }
                    tokens.reject(token);
                    if (attempt != 0) {
                        throw failure;
                    }
                }
            }
        }
    }
}
