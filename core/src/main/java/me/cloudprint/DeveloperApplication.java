package me.cloudprint;

import java.net.URI;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A single Developer Application and signing key. Keep it on your server. */
public final class DeveloperApplication {
    private final Transport transport;
    private final String accountOrigin;
    private final Signer signer;
    private final PartnerApi partner;
    private final LinkedHashMap<Scope, PrintClient.Renewable> sessions = new LinkedHashMap<>(16, 0.75f, true);

    DeveloperApplication(Transport transport, String accountOrigin, Signer signer) {
        this.transport = transport;
        this.accountOrigin = accountOrigin;
        this.signer = signer;
        partner = new PartnerApi(transport, signer);
    }

    /** Builds a consent link. Persist state before redirecting the browser. */
    public URI authorizationUrl(URI redirectUri, String state, Set<Permission> permissions) {
        Callbacks.validate(redirectUri, state, false);
        return URI.create(accountOrigin + "/app/installations/new?client_id=" + Wire.encode(signer.clientId())
                + "&redirect_uri=" + Wire.encode(redirectUri.toString()) + "&state=" + Wire.encode(state)
                + "&permissions=" + Wire.encode(Permission.scope(Permission.ordered(permissions))));
    }

    /** Uses all effective permissions for an installation from a trusted tenant mapping. */
    public PrintClient.Renewable installation(UUID installationId) {
        return installation(installationId, null);
    }

    /** Restricts a customer installation to a nonempty permission set, or all if omitted. */
    public PrintClient.Renewable installation(UUID installationId, @Nullable Set<Permission> permissions) {
        return scoped(installationId, null, permissions);
    }

    /** Uses all effective permissions and checks the account against the managed relationship. */
    public PrintClient.Renewable installation(ManagedAccount account) {
        return installation(account, null);
    }

    /** Verifies both installation and account identity before caching a managed token. */
    public PrintClient.Renewable installation(ManagedAccount account, @Nullable Set<Permission> permissions) {
        UUID installationId = account.installationId();
        if (installationId == null) {
            throw new IllegalArgumentException("The account has no installation");
        }
        return scoped(installationId, account.cloudprintAccountId(), permissions);
    }

    private synchronized PrintClient.Renewable scoped(UUID installationId, @Nullable UUID accountId,
                                                      @Nullable Set<Permission> permissions) {
        var requested = permissions == null ? List.<Permission>of() : Permission.ordered(permissions);
        var key = new Scope(Objects.requireNonNull(installationId), accountId, requested);
        var client = sessions.computeIfAbsent(key, k -> new PrintClient.Renewable(transport,
                Tokens.installation(transport, signer, installationId, accountId, requested)));
        if (sessions.size() > 256) {
            sessions.pollFirstEntry();
        }
        return client;
    }

    /** Provision accounts, issue invitations and manage access. */
    public ManagedAccounts managedAccounts() {
        return new ManagedAccounts(partner);
    }

    /** Fetches usage for the current period. */
    public Call<Usage> usage() {
        return partner.get("/usage", Decoder.model(Usage.class));
    }

    /** Fetches usage for the specified month. */
    public Call<Usage> usage(YearMonth period) {
        if (period.getYear() < 0 || period.getYear() > 9999) {
            throw new IllegalArgumentException("Expected a four-digit year");
        }
        return partner.get("/usage?period=" + period,
                Decoder.model(Usage.class).requiring(usage -> period.equals(usage.period())));
    }

    private record Scope(UUID installationId, @Nullable UUID accountId, List<Permission> permissions) {}
}
