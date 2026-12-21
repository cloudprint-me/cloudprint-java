package me.cloudprint;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Regenerate the operation index from the exact bytes used by the contract tests. */
class SnapshotTest {
    @Test
    void referenceMatchesTheCommittedSnapshot() throws Exception {
        byte[] source = Files.readAllBytes(Path.of("src/test/resources/openapi.json"));
        assertEquals(render(source), Files.readString(Path.of("../docs/operations.md")),
                "The operation index differs from the OpenAPI snapshot");
    }

    static String render(byte[] source) throws Exception {
        var rows = new TreeMap<String, String>();
        Wire.JSON.readTree(source).required("paths").forEachEntry((path, methods) ->
                methods.forEachEntry((method, operation) -> {
                    String name = operation.required("operationId").stringValue();
                    String endpoint = method.toUpperCase(Locale.ROOT) + " " + path;
                    var responses = operation.required("responses").propertyNames().stream()
                            .filter(status -> status.startsWith("2")).sorted().toList();
                    String row = "| `" + name + "` | `" + endpoint + "` | " + authentication(operation)
                            + " | " + String.join(", ", responses) + " |\n";
                    if (rows.put(endpoint, row) != null || responses.isEmpty()) {
                        throw new IllegalArgumentException("Invalid OpenAPI operation");
                    }
                }));
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        return """
                # Public API operations

                Generated from the [OpenAPI snapshot](https://github.com/cloudprint-me/cloudprint-java/blob/main/core/src/test/resources/openapi.json).
                See the [API guide](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#api-guide) for SDK methods.

                | Operation | HTTP request | Authentication | Success |
                | --- | --- | --- | --- |
                """ + String.join("", rows.values()) + "\nSnapshot SHA-256 `" + hash + "`\n";
    }

    private static String authentication(JsonNode operation) {
        var auth = operation.path("security").path(0);
        if (auth.has("BearerAuth")) {
            return "Bearer token";
        }
        if (auth.has("developerApplicationAssertion")) {
            return "Application assertion";
        }
        if (operation.has("security") && !operation.get("security").isEmpty()) {
            throw new IllegalArgumentException("Unknown authentication scheme");
        }
        return operation.at("/requestBody/content").has("application/x-www-form-urlencoded")
                ? "Client credentials" : "Public";
    }
}
