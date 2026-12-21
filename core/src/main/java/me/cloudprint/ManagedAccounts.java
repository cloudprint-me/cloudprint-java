package me.cloudprint;

import java.util.LinkedHashMap;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Application-scoped managed relationships. Use the relationship ID for administration. */
public final class ManagedAccounts {
    private static final String ACCOUNTS = "/accounts";
    // Only read operations return PartnerManagedAccountView. Writes omit health.
    private static final Decoder<ManagedAccount> VIEW = node -> {
        node.required("health").requireNonNull();
        return Wire.JSON.treeToValue(node, ManagedAccount.class);
    };
    private static final Decoder<Page<ManagedAccount>> PAGE = Decoder.page("data", VIEW);
    private final PartnerApi api;

    ManagedAccounts(PartnerApi api) {
        this.api = api;
    }

    /** Provisions an account with the default application permissions. */
    public Call<ManagedAccount> create(String externalCustomerId, String name, Onboarding onboarding,
                                       String idempotencyKey) {
        return create(externalCustomerId, name, onboarding, idempotencyKey, null);
    }

    /** Creates the account and its first invitation. Persist the key and exact input before executing. */
    public Call<ManagedAccount> create(String externalCustomerId, String name, Onboarding onboarding,
                                       String idempotencyKey, @Nullable Set<Permission> permissions) {
        var body = new LinkedHashMap<String, Object>();
        body.put("external_customer_id", Wire.text(externalCustomerId, 160));
        body.put("name", Wire.text(name, 120));
        body.put("agent_onboarding", onboarding);
        if (permissions != null) {
            body.put("permissions", Permission.ordered(permissions));
        }
        return api.create(ACCOUNTS, idempotencyKey, body, Decoder.model(ManagedAccount.class)
                .requiring(account -> externalCustomerId.trim().equals(account.externalCustomerId())), 201, 200);
    }

    /** Fetches current readiness and health. */
    public Call<ManagedAccount> get(UUID relationshipId) {
        return api.get(path(relationshipId), VIEW.requiring(account -> relationshipId.equals(account.relationshipId())));
    }

    /** Iterates over all managed accounts, fetching pages on demand. */
    public Pager<ManagedAccount> all() {
        return new Pager<>(50, this::list);
    }

    /** Fetches the first page. */
    public Call<Page<ManagedAccount>> list() {
        return list(50, null);
    }

    /** Paginates relationships with a UUID cursor. */
    public Call<Page<ManagedAccount>> list(int limit, @Nullable String cursor) {
        return api.get(ACCOUNTS + Wire.page(limit, cursor == null ? null : Wire.uuid(cursor).toString()),
                node -> {
                    var page = PAGE.decode(node);
                    String next = page.nextCursor();
                    return next == null ? page : new Page<>(page.items(), Wire.uuid(next).toString());
                });
    }

    /** Looks up a stable external customer ID without a cursor. */
    public Call<Page<ManagedAccount>> find(String externalCustomerId) {
        String customer = Wire.text(externalCustomerId, 160);
        return api.get(ACCOUNTS + "?external_customer_id=" + Wire.encode(customer),
                PAGE.requiring(page -> page.nextCursor() == null && page.items().size() <= 1
                        && page.items().stream().allMatch(account -> customer.trim().equals(account.externalCustomerId()))));
    }

    /** Temporarily disables access. */
    public Call<ManagedAccount> suspend(UUID relationshipId) {
        return change(relationshipId, "/suspend");
    }

    /** Resumes a suspended relationship. */
    public Call<ManagedAccount> resume(UUID relationshipId) {
        return change(relationshipId, "/resume");
    }

    /** Permanently closes this relationship. */
    public Call<ManagedAccount> close(UUID relationshipId) {
        return change(relationshipId, "/close");
    }

    /** Manage pending and claimed invitations. */
    public Invitations invitations(UUID relationshipId) {
        return new Invitations(api, path(relationshipId) + "/agent-enrollments");
    }

    /** List or revoke connected computers. */
    public ManagedAgents agents(UUID relationshipId) {
        return new ManagedAgents(api, path(relationshipId) + "/agents");
    }

    private Call<ManagedAccount> change(UUID relationshipId, String action) {
        return api.change(path(relationshipId) + action, Decoder.model(ManagedAccount.class)
                .requiring(account -> relationshipId.equals(account.relationshipId())));
    }

    private static String path(UUID id) {
        return ACCOUNTS + "/" + id.toString();
    }
}
