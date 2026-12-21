package me.cloudprint;

import java.net.URI;
import java.net.http.HttpClient;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Thread-safe transport owner. Create once, reuse across credentials and installations,
 * then close after all calls have finished. Child clients share its connection pool.
 */
public final class CloudPrint implements AutoCloseable {
    private static final String DEFAULT_API_ORIGIN = "https://public-api.cloudprint.me";

    private final Transport transport;
    private final String accountOrigin;

    private CloudPrint(Builder config) {
        accountOrigin = config.accountOrigin;
        transport = new Transport(config.apiOrigin, config.audienceOrigin, config.client, config.timeout, config.requestId);
    }

    /** Creates a client for the production API. */
    public static CloudPrint create() {
        return builder().build();
    }

    /** Configures timeouts, endpoints, correlation IDs or a borrowed HTTP client. */
    public static Builder builder() {
        return new Builder();
    }

    /** Uses all scopes granted to an Account API Client. Reuse this handle for token caching. */
    public PrintClient.Renewable account(String clientId, String clientSecret) {
        return account(clientId, clientSecret, null);
    }

    /** Uses an explicit nonempty scope set, or all granted scopes when omitted. */
    public PrintClient.Renewable account(String clientId, String clientSecret, @Nullable Set<Permission> scopes) {
        var requested = scopes == null ? List.<Permission>of() : Permission.ordered(scopes);
        return new PrintClient.Renewable(transport, Tokens.account(transport, clientId, clientSecret, requested));
    }

    /**
     * Uses one existing Print API access token exactly as supplied, without renewal or a 401 retry.
     * Pass the token only, without the Bearer prefix. No token metadata is available on this handle.
     */
    public PrintClient bearer(String accessToken) {
        return new PrintClient.Bearer(transport, accessToken);
    }

    /** Creates a Developer Application handle. The key stays local and must support RS256. */
    public DeveloperApplication application(String clientId, String keyId, RSAPrivateKey privateKey) {
        return new DeveloperApplication(transport, accountOrigin, new Signer(clientId, keyId, privateKey));
    }

    /**
     * Delegates signing to an external key. The registered RSA public key verifies each
     * signature locally before the assertion can be sent. The private key never enters the SDK.
     */
    public DeveloperApplication application(String clientId, String keyId, RSAPublicKey publicKey, Rs256Signer signer) {
        return new DeveloperApplication(transport, accountOrigin, new Signer(clientId, keyId, publicKey, signer));
    }

    /** Public installer catalog and streaming downloads. */
    public Downloads downloads() {
        return new Downloads(transport);
    }

    /** Closes owned resources. A supplied HTTP client remains open. */
    @Override
    public void close() {
        transport.close();
    }

    /** Mutable configuration. Use a separate builder per configuration. */
    public static final class Builder {
        private @Nullable HttpClient client;
        private String apiOrigin = DEFAULT_API_ORIGIN;
        private String audienceOrigin = DEFAULT_API_ORIGIN;
        private String accountOrigin = "https://my.cloudprint.me";
        private Duration timeout = Duration.ofSeconds(60);
        private Supplier<String> requestId = () -> UUID.randomUUID().toString();

        private Builder() {}

        /**
         * Routes API requests to a trusted origin without changing the Developer Application JWT audience.
         * HTTP is accepted only for local testing on loopback.
         */
        public Builder apiOrigin(URI origin) {
            apiOrigin = Wire.origin(origin, true);
            return this;
        }

        /**
         * Sets the trusted HTTPS origin for Developer Application JWT audiences in an independent
         * environment. The SDK appends the required path. This setting does not route requests.
         */
        public Builder audienceOrigin(URI origin) {
            audienceOrigin = Wire.origin(origin, false);
            return this;
        }

        /** Trusted Account UI origin for consent links. */
        public Builder accountOrigin(URI origin) {
            accountOrigin = Wire.origin(origin, true);
            return this;
        }

        /** Positive deadline for each HTTP attempt including response transfer. */
        public Builder timeout(Duration value) {
            if (!value.isPositive() || value.compareTo(Duration.ofDays(1)) > 0) {
                throw new IllegalArgumentException("Timeout must be positive and at most one day");
            }
            timeout = value;
            return this;
        }

        /** Supplies a safe correlation ID for each exchange. The supplier must be thread-safe. */
        public Builder requestId(Supplier<String> supplier) {
            requestId = Objects.requireNonNull(supplier);
            return this;
        }

        /** Borrows a trusted client with redirects, authenticators and cookies disabled. */
        public Builder httpClient(HttpClient trusted) {
            if (trusted.followRedirects() != HttpClient.Redirect.NEVER || trusted.authenticator().isPresent()
                    || trusted.cookieHandler().isPresent()) {
                throw new IllegalArgumentException("Disable redirects, authentication and cookies");
            }
            client = trusted;
            return this;
        }

        /** Builds an independent transport. */
        public CloudPrint build() {
            return new CloudPrint(this);
        }
    }
}
