package me.cloudprint;

import static me.cloudprint.Schema.ID;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.PublicKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AudienceTest {
    private static final String CANONICAL = "https://public-api.cloudprint.me";
    private static final String GATEWAY = "https://gateway.example.test:8443";
    private static final String INDEPENDENT = "https://issuer.example.test:9443";
    private static final String TOKEN_PATH = "/developer-api/v1/app-installations/" + ID + "/access-tokens";

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {GATEWAY, "https://gateway.example.test/", "http://127.0.0.1:8080"})
    void signsCanonicalAudiencesAndRoutesToConfiguredOrigin(String override) throws Exception {
        var builder = CloudPrint.builder();
        if (override != null) {
            builder.apiOrigin(URI.create(override));
        }
        checkRoutes(builder, URI.create(override == null ? CANONICAL : override), CANONICAL);
    }

    @Test
    void explicitAudienceOnlyChangesSignedClaims() throws Exception {
        var builder = CloudPrint.builder().apiOrigin(URI.create(GATEWAY))
                .audienceOrigin(URI.create(INDEPENDENT + "/"));
        checkRoutes(builder, URI.create(GATEWAY), INDEPENDENT);
    }

    private static void checkRoutes(CloudPrint.Builder builder, URI origin, String audience) throws Exception {
        var http = new Capture();
        var keys = MockApi.keys();
        try (var sdk = builder.httpClient(http).build()) {
            var app = MockApi.application(sdk, keys);
            var consent = app.authorizationUrl(URI.create("https://client.example.test/callback"),
                    "state", Set.of(Permission.PRINTERS_READ));
            assertEquals("my.cloudprint.me", consent.getAuthority());
            assertThrows(TransportException.class, app.managedAccounts().list()::execute);
            assertThrows(TransportException.class, app.installation(ID).accessToken()::execute);
        }
        assertEquals(2, http.requests.size());
        assertAll(
                () -> check(http.requests.getFirst(), origin.resolve("/partner-api/v1/accounts?limit=50"),
                        audience + "/partner-api/v1", keys.getPublic()),
                () -> check(http.requests.getLast(), origin.resolve(TOKEN_PATH), audience + TOKEN_PATH, keys.getPublic()));
    }

    private static void check(HttpRequest request, URI url, String audience, PublicKey key) throws Exception {
        assertEquals(url, request.uri());
        String auth = request.headers().firstValue("Authorization").orElseThrow();
        assertEquals(audience, MockApi.verifiedClaims(auth, key).required("aud").stringValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://issuer.example.test", "http://127.0.0.1:8080", "http://localhost", "https://private@issuer.example.test",
            INDEPENDENT + "/partner-api/v1", INDEPENDENT + "?private", INDEPENDENT + "#private",
            "https://issuer.example.test:0", "https://issuer.example.test:65536", "https:/missing-host"
    })
    void invalidAudienceIsRejectedAtConfigurationTime(String origin) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> CloudPrint.builder().audienceOrigin(URI.create(origin)));
        assertFalse(error.toString().contains("private"));
    }

    @Test
    void clientsUsingOneGatewayCacheInstallationTokensIndependently() throws Exception {
        var keys = MockApi.keys();
        var audiences = new CopyOnWriteArrayList<String>();
        String body = new Schema().response("IssuedInstallationAccessToken");
        try (var server = new MockApi(exchange -> {
            assertEquals(TOKEN_PATH, exchange.getRequestURI().getPath());
            var claims = MockApi.verifiedClaims(exchange.getRequestHeaders().getFirst("Authorization"), keys.getPublic());
            String audience = claims.required("aud").stringValue();
            audiences.add(audience);
            String value = audience.equals(CANONICAL + TOKEN_PATH) ? "first" : "second";
            MockApi.respond(exchange, 200, body.replace("private-bearer", value));
        })) {
            var builder = server.builder();
            try (var first = builder.build(); var second = builder.audienceOrigin(URI.create(INDEPENDENT)).build()) {
                var app = MockApi.application(first, keys);
                var other = MockApi.application(second, keys);
                for (int i = 0; i < 2; i++) {
                    assertEquals("first", app.installation(ID).accessToken().execute().value());
                    assertEquals("second", other.installation(ID).accessToken().execute().value());
                }
                assertEquals(List.of(CANONICAL + TOKEN_PATH, INDEPENDENT + TOKEN_PATH), audiences);
            }
        }
    }

    /** Fails before any DNS lookup or connection attempt. */
    private static final class Capture extends HttpClient {
        private final List<HttpRequest> requests = new ArrayList<>();

        @Override public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler)
                throws IOException {
            requests.add(request);
            throw new IOException();
        }

        @Override public Redirect followRedirects() { return Redirect.NEVER; }
        @Override public Optional<CookieHandler> cookieHandler() { return Optional.empty(); }
        @Override public Optional<Authenticator> authenticator() { return Optional.empty(); }
        @Override public Optional<ProxySelector> proxy() { return Optional.empty(); }
        @Override public Optional<Duration> connectTimeout() { return Optional.empty(); }
        @Override public Optional<Executor> executor() { return Optional.empty(); }
        @Override public Version version() { return Version.HTTP_2; }
        @Override public SSLContext sslContext() { throw new UnsupportedOperationException(); }
        @Override public SSLParameters sslParameters() { throw new UnsupportedOperationException(); }
        @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(
                HttpRequest request, HttpResponse.BodyHandler<T> handler) {
            throw new UnsupportedOperationException();
        }
        @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(
                HttpRequest request, HttpResponse.BodyHandler<T> handler, HttpResponse.PushPromiseHandler<T> push) {
            throw new UnsupportedOperationException();
        }
    }
}
