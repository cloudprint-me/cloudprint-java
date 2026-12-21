package me.cloudprint;

import static java.net.http.HttpRequest.BodyPublishers;
import static me.cloudprint.Wire.JSON;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/** One cache per credential and immutable authorization scope. */
final class Tokens {
    private final Supplier<AccessToken> issuer;
    private final ReentrantLock lock = new ReentrantLock();
    private final AtomicReference<@Nullable AccessToken> cached = new AtomicReference<>();

    private Tokens(Supplier<AccessToken> issuer) {
        this.issuer = issuer;
    }

    static Tokens account(Transport transport, String id, String secret, List<Permission> scopes) {
        if (id.isBlank() || secret.isBlank()) {
            throw new IllegalArgumentException("Provide client ID and secret");
        }
        String form = "grant_type=client_credentials&client_id=" + Wire.encode(id)
                + "&client_secret=" + Wire.encode(secret)
                + (scopes.isEmpty() ? "" : "&scope=" + Wire.encode(Permission.scope(scopes)));
        return new Tokens(() -> {
            var request = transport.request("/oauth/token")
                    .header("Content-Type", "application/x-www-form-urlencoded").POST(BodyPublishers.ofString(form));
            Instant start = Instant.now();
            return transport.json(request, root -> read(root, start, scopes, null, null));
        });
    }

    static Tokens installation(Transport transport, Signer signer, UUID installation,
                               @Nullable UUID account, List<Permission> permissions) {
        String path = "/developer-api/v1/app-installations/" + installation + "/access-tokens";
        var body = JSON.writeValueAsBytes(permissions.isEmpty() ? Map.of() : Map.of("permissions", permissions));
        return new Tokens(() -> {
            Instant start = Instant.now();
            var request = transport.request(path)
                    .header("Authorization", "Bearer " + signer.assertion(transport.audience(path)))
                    .header("Content-Type", "application/json").POST(BodyPublishers.ofByteArray(body));
            return transport.json(request, root -> read(root, start, permissions, installation, account));
        });
    }

    private static AccessToken read(JsonNode root, Instant start, List<Permission> requested,
                                    @Nullable UUID installation, @Nullable UUID expectedAccount) {
        String token = Wire.bearer(root.required("access_token").stringValue());
        JsonNode ttl = root.required("expires_in");
        if (!"Bearer".equalsIgnoreCase(root.required("token_type").stringValue())
                || !ttl.isIntegralNumber()
                || !ttl.canConvertToLong() || ttl.longValue() <= 0) {
            throw new IllegalArgumentException();
        }
        Set<Permission> granted = EnumSet.noneOf(Permission.class);
        UUID account = null;
        if (installation == null) {
            for (String scope : root.required("scope").stringValue().split(" ")) {
                granted.add(JSON.convertValue(scope, Permission.class));
            }
        } else {
            account = Wire.uuid(root.required("account_id").stringValue());
            if (!installation.equals(Wire.uuid(root.required("installation_id").stringValue()))
                    || expectedAccount != null && !account.equals(expectedAccount)) {
                throw new IllegalArgumentException();
            }
            for (var permission : JSON.treeToValue(root.required("permissions"), Permission[].class)) {
                if (!granted.add(permission)) {
                    throw new IllegalArgumentException();
                }
            }
        }
        if (granted.isEmpty() || !requested.isEmpty() && !granted.equals(Set.copyOf(requested))) {
            throw new IllegalArgumentException();
        }
        return new AccessToken(token, start.plusSeconds(ttl.longValue()), granted, installation, account);
    }

    AccessToken get() {
        try {
            lock.lockInterruptibly();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Token request interrupted");
        }
        try {
            AccessToken token = cached.get();
            if (token == null || !token.expiresAt().isAfter(Instant.now().plusSeconds(30))) {
                token = issuer.get();
                cached.set(token);
            }
            return token;
        } finally {
            lock.unlock();
        }
    }

    void reject(AccessToken rejected) {
        // A late 401 must never discard a newer token, even if its string happens to match.
        cached.compareAndSet(rejected, null);
    }
}
