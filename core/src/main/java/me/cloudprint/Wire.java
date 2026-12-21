package me.cloudprint;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

final class Wire {
    static final JsonMapper JSON = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .addModule(new SimpleModule().addDeserializer(UUID.class, new ValueDeserializer<UUID>() {
                @Override
                public UUID deserialize(JsonParser parser, DeserializationContext context) {
                    if (parser.currentToken() != JsonToken.VALUE_STRING) {
                        throw new IllegalArgumentException("Expected a UUID string");
                    }
                    return uuid(parser.getString());
                }
            }))
            .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                    DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private Wire() {}

    static String encode(String input) {
        return URLEncoder.encode(input, StandardCharsets.UTF_8).replace("+", "%20").replace("*", "%2A");
    }

    static void checkLimit(int limit) {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("Expected a limit between 1 and 100");
        }
    }

    static String page(int limit, @Nullable String cursor) {
        checkLimit(limit);
        if (cursor != null && cursor.isBlank()) {
            throw new IllegalArgumentException("Expected a nonempty cursor");
        }
        return "?limit=" + limit + (cursor == null ? "" : "&cursor=" + encode(cursor));
    }

    static UUID uuid(String value) {
        if (!value.matches("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) {
            throw new IllegalArgumentException("Expected a canonical UUID");
        }
        return UUID.fromString(value);
    }

    static String bearer(String token) {
        if (!token.matches("[A-Za-z0-9._~+/-]+=*")) {
            throw new IllegalArgumentException("Expected a raw bearer token");
        }
        return token;
    }

    static String key(String value, int max) {
        if (value.length() > max || !value.matches("[!-~]+")) {
            throw new IllegalArgumentException("Expected 1–" + max + " visible ASCII characters without spaces");
        }
        return value;
    }

    static String text(String value, int max) {
        if (value.isBlank() || value.codePointCount(0, value.length()) > max
                || value.chars().anyMatch(c -> c < 32 || c == 127)) {
            throw new IllegalArgumentException("Expected 1–" + max + " characters without controls");
        }
        return value;
    }

    static URI checkedUri(URI uri, boolean loopback) {
        String host = uri.getHost();
        if (host == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || uri.getPort() > 65535 || uri.getPort() == 0
                || !("https".equalsIgnoreCase(uri.getScheme())
                || loopback && "http".equalsIgnoreCase(uri.getScheme())
                && Set.of("localhost", "127.0.0.1", "[::1]").contains(host.toLowerCase(Locale.ROOT)))) {
            throw new IllegalArgumentException("Expected an HTTPS URL without user info or fragment");
        }
        return uri;
    }

    static void checkInvitation(URI uri) {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getPort() == 0 || uri.getPort() > 65535) {
            throw new IllegalArgumentException("Expected a secure invitation URL");
        }
    }

    static String origin(URI uri, boolean allowHttpLoopback) {
        checkedUri(uri, allowHttpLoopback);
        if (uri.getRawQuery() != null || !Set.of("", "/").contains(uri.getRawPath())) {
            throw new IllegalArgumentException("Expected an origin without path or query");
        }
        return uri.getScheme() + "://" + uri.getRawAuthority();
    }
}
