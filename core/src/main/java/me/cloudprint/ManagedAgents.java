package me.cloudprint;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Computers connected to one managed account. */
public final class ManagedAgents {
    private final PartnerApi api;
    private final String path;

    ManagedAgents(PartnerApi api, String path) {
        this.api = api;
        this.path = path;
    }

    /** Iterates over all managed computers, fetching pages on demand. */
    public Pager<ManagedAgent> all() {
        return new Pager<>(50, this::list);
    }

    /** Fetches the first page. */
    public Call<Page<ManagedAgent>> list() {
        return list(50, null);
    }

    /** Fetches the requested page. */
    public Call<Page<ManagedAgent>> list(int limit, @Nullable String cursor) {
        return api.get(path + Wire.page(limit, cursor), Decoder.page("data", ManagedAgent.class));
    }

    /** Revokes a connected computer. */
    public Call<@Nullable Void> revoke(UUID agentId) {
        return api.revoke(path + "/" + agentId);
    }
}
