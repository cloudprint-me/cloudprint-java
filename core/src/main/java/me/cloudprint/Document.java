package me.cloudprint;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** One document source for a print. Omit the RAW language for PDF. */
public final class Document {
    private enum Source {
        UPLOADED("document_id", ""),
        BASE64("document_base64", "/from-base64"),
        URL("document_url", "/from-url");

        final String field;
        final String route;

        Source(String field, String route) {
            this.field = field;
            this.route = route;
        }
    }

    private final Source source;
    private final Supplier<String> content;
    private final @Nullable String filename;
    private final @Nullable RawLanguage language;

    private Document(Source source, Supplier<String> content, @Nullable String filename, @Nullable RawLanguage language) {
        this.source = source;
        this.content = content;
        this.filename = filename == null ? null : filename(filename);
        this.language = language;
    }

    /** A document previously uploaded to this account. */
    public static Document id(UUID documentId) {
        return new Document(Source.UPLOADED, documentId::toString, null, null);
    }

    /** A Base64-encoded PDF without a data URI prefix. */
    public static Document base64(String content) {
        return base64(content, null, null);
    }

    /** A Base64-encoded PDF or RAW document. */
    public static Document base64(String content, @Nullable String filename, @Nullable RawLanguage language) {
        if (content.isBlank()) {
            throw new IllegalArgumentException("Document content is empty");
        }
        return new Document(Source.BASE64, () -> content, filename, language);
    }

    /** A small local PDF. Use multipart upload for large files. */
    public static Document file(Path path) {
        return file(path, null);
    }

    /** Reads the file once per execution for a single Base64 print request. */
    public static Document file(Path path, @Nullable RawLanguage language) {
        return new Document(Source.BASE64, () -> {
            try {
                return Base64.getEncoder().encodeToString(Files.readAllBytes(path));
            } catch (IOException failure) {
                throw new TransportException("Cannot read the print file", null);
            }
        }, basename(path), language);
    }

    /** A public HTTPS PDF URL fetched by CloudPrint. */
    public static Document url(URI url) {
        return url(url, null, null);
    }

    /** A public HTTPS URL for a PDF or RAW document. */
    public static Document url(URI url, @Nullable String filename, @Nullable RawLanguage language) {
        return new Document(Source.URL, Wire.checkedUri(url, false)::toString, filename, language);
    }

    static String basename(Path path) {
        Path name = path.getFileName();
        if (name == null) {
            throw new IllegalArgumentException("Expected a path with a filename");
        }
        return name.toString();
    }

    static String filename(String name) {
        if (name.isBlank() || name.equals(".") || name.equals("..")
                || name.chars().anyMatch(c -> c < 32 || c == 127 || c == '"' || c == '/' || c == '\\')) {
            throw new IllegalArgumentException("Expected a filename without path components, quotes or controls");
        }
        return name;
    }

    boolean matches(PrintJob job) {
        return source == Source.UPLOADED
                ? content.get().equals(job.documentId().toString())
                : language == job.documentRawLanguage();
    }

    String route() {
        return source.route;
    }

    void apply(Map<String, Object> body) {
        body.put(source.field, content.get());
        if (source != Source.UPLOADED) {
            body.put("document_format", DocumentFormat.forLanguage(language));
        }
        if (language != null) {
            body.put("document_raw_language", language);
        }
        if (filename != null) {
            body.put("document_filename", filename);
        }
    }
}
