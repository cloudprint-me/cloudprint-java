package me.cloudprint;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.net.URI;
import java.net.URLDecoder;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Helpers for a callback received at your registered endpoint. Bind a random state to the
 * customer and session, consume it once and confirm the result with the API.
 */
public final class Callbacks {
    private static final Set<String> CONSENT = Set.of("installation_id", "setup_action", "state");
    private static final Set<String> ONBOARDING = Set.of("result", "agent_id", "state");
    private static final SecureRandom RANDOM = new SecureRandom();

    private Callbacks() {}

    /** Generates 256 bits of opaque URL-safe state. */
    public static String newState() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Returns the installed or updated installation ID, or null on cancellation. */
    public static @Nullable UUID installation(URI callback, String expectedState) {
        var query = verified(callback, expectedState, CONSENT);
        return switch (query.getOrDefault("setup_action", "")) {
            case "installed", "permissions_updated" -> Wire.uuid(query.getOrDefault("installation_id", ""));
            case "cancelled" -> absent(query, "installation_id");
            default -> throw new IllegalArgumentException("Invalid consent result");
        };
    }

    /** Returns the agent ID to verify against this invitation, or null for an expired link. */
    public static @Nullable UUID onboarding(URI callback, String expectedState) {
        var query = verified(callback, expectedState, ONBOARDING);
        return switch (query.getOrDefault("result", "")) {
            case "ready" -> Wire.uuid(query.getOrDefault("agent_id", ""));
            case "expired" -> absent(query, "agent_id");
            default -> throw new IllegalArgumentException("Invalid onboarding result");
        };
    }

    private static @Nullable UUID absent(Map<String, String> query, String id) {
        if (query.containsKey(id)) {
            throw new IllegalArgumentException("Unexpected callback identifier");
        }
        return null;
    }

    private static Map<String, String> verified(URI callback, String expected, Set<String> fields) {
        var query = parse(callback, fields);
        if (expected.isBlank() || !MessageDigest.isEqual(expected.getBytes(UTF_8),
                query.getOrDefault("state", "").getBytes(UTF_8))) {
            throw new IllegalArgumentException("Invalid callback state");
        }
        return query;
    }

    static void validate(URI uri, String state, boolean onboarding) {
        Wire.checkedUri(uri, true);
        Set<String> reserved = onboarding ? ONBOARDING : CONSENT;
        String raw = uri.toString();
        if (raw.getBytes(UTF_8).length > 2048 || raw.contains("*")) {
            throw new IllegalArgumentException("Expected a redirect URI of at most 2048 bytes without wildcards");
        }
        if (parse(uri, reserved).keySet().stream().anyMatch(key -> {
            // The server parses PHP array syntax and normalizes dots and spaces.
            int bracket = key.indexOf('[');
            String base = bracket < 0 ? key : key.substring(0, bracket);
            return reserved.contains(base.replace('.', '_').replace(' ', '_'));
        })) {
            throw new IllegalArgumentException("Invalid redirect URI or reserved parameter");
        }
        int limit = onboarding ? 512 : 1024;
        if (Wire.text(state, limit).getBytes(UTF_8).length > limit || !state.strip().equals(state)) {
            throw new IllegalArgumentException("Invalid callback state");
        }
    }

    private static Map<String, String> parse(URI uri, Set<String> fields) {
        var values = new HashMap<String, String>();
        String raw = uri.getRawQuery();
        if (uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Unexpected callback fragment");
        }
        if (raw != null) {
            for (String part : raw.split("&")) {
                String[] pair = part.split("=", 2);
                String name = URLDecoder.decode(pair[0], UTF_8);
                String value = pair.length == 1 ? "" : URLDecoder.decode(pair[1], UTF_8);
                if (values.putIfAbsent(name, value) != null && fields.contains(name)) {
                    throw new IllegalArgumentException("Duplicate callback parameter");
                }
            }
        }
        return values;
    }
}
