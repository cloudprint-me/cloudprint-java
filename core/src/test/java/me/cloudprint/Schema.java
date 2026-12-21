package me.cloudprint;

import static me.cloudprint.Wire.JSON;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

final class Schema {
    static final UUID ID = UUID.fromString("0198b5c4-5ca1-7000-8000-000000000001");
    static final String LINK = "https://connect.example/setup#token=private";
    private final JsonNode api;

    Schema() throws IOException {
        String external = System.getenv("CLOUDPRINT_OPENAPI");
        try (var input = external == null ? getClass().getResourceAsStream("/openapi.json")
                : Files.newInputStream(Path.of(external))) {
            api = JSON.readTree(input);
        }
    }

    Map<String, JsonNode> routes() {
        var routes = new LinkedHashMap<String, JsonNode>();
        api.get("paths").forEachEntry((path, methods) -> methods.forEachEntry((method, operation) -> {
            String route = method.toUpperCase(java.util.Locale.ROOT) + " " + path
                    .replace("{filename}", "setup.pkg").replaceAll("[{][a-zA-Z]+Id[}]", ID.toString());
            if (route.contains("{action}")) {
                for (JsonNode param : operation.required("parameters")) {
                    if ("action".equals(param.path("name").asString(""))) {
                        for (JsonNode action : param.required("schema").required("enum")) {
                            routes.put(route.replace("{action}", action.stringValue()), operation);
                        }
                    }
                }
            } else {
                routes.put(route, operation);
            }
        }));
        return routes;
    }

    JsonNode resolve(JsonNode node) {
        return node.has("$ref") ? api.at(node.get("$ref").stringValue().substring(1)) : node;
    }

    String response(String model) {
        return JSON.writeValueAsString(sample(api.at("/components/schemas/" + model), ""));
    }

    Object sample(JsonNode schema, String field) {
        schema = resolve(schema);
        if (schema.has("properties") || schema.has("allOf")) {
            Map<String, Object> object = new LinkedHashMap<>();
            for (var part : schema.path("allOf")) {
                properties(resolve(part), object);
            }
            properties(schema, object);
            return object;
        }
        if (schema.has("items")) {
            return List.of(sample(schema.get("items"), field));
        }
        String format = schema.path("format").asString("");
        if (format.equals("uuid")) {
            return ID.toString();
        }
        if (format.equals("date-time")) {
            return "2026-09-10T12:15:30+02:00";
        }
        if (field.equals("document_raw_language")) {
            return null;
        }
        if (schema.has("enum")) {
            List<String> choices = new ArrayList<>();
            schema.get("enum").forEach(value -> choices.add(value.stringValue()));
            if (choices.contains("active")) {
                return "active";
            }
            return choices.contains("printers:read") ? "printers:read" : choices.getFirst();
        }
        var type = schema.required("type");
        return switch (field) {
            case "period" -> "2026-09";
            case "external_customer_id" -> "shop/1";
            case "expires_in" -> 3600;
            case "token_type" -> "Bearer";
            case "scope", "scopes", "permissions" -> "printers:read";
            case "access_token" -> "private-bearer";
            case "filename" -> "setup.pkg";
            case "mime_type", "document_mime_type" -> "application/pdf";
            case "sha256" -> "a".repeat(64);
            case "agent_onboarding_url" -> LINK;
            case "download_url" -> "/agent-download-api/v1/installers/setup.pkg";
            case "next_cursor" -> "next/+ =";
            case "dpi" -> 203;
            default -> switch ((type.isArray() ? type.get(0) : type).stringValue()) {
                case "integer" -> 1;
                case "number" -> 1.25;
                case "boolean" -> true;
                default -> "sample";
            };
        };
    }

    private void properties(JsonNode schema, Map<String, Object> target) {
        schema.path("properties").forEachEntry((name, value) -> target.put(name, sample(value, name)));
    }
}
