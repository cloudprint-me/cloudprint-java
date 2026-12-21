package me.cloudprint;

import java.util.LinkedHashMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Agent enrollments for one managed account. */
public final class Invitations {
    private final PartnerApi api;
    private final String path;

    Invitations(PartnerApi api, String path) {
        this.api = api;
        this.path = path;
    }

    /** Issues a new one-time link. */
    public Call<IssuedInvitation> create(Onboarding onboarding, String idempotencyKey) {
        return create(onboarding, idempotencyKey, null, null);
    }

    /** Optionally names the computer and replaces a specific unused enrollment. */
    public Call<IssuedInvitation> create(Onboarding onboarding, String idempotencyKey,
                                         @Nullable String name, @Nullable UUID replacesEnrollmentId) {
        var body = new LinkedHashMap<String, Object>();
        body.put("agent_onboarding", onboarding);
        if (name != null) {
            body.put("name", Wire.text(name, 255));
        }
        if (replacesEnrollmentId != null) {
            body.put("replaces_enrollment_id", replacesEnrollmentId);
        }
        return api.create(path, idempotencyKey, body, Decoder.model(IssuedInvitation.class), 201);
    }

    /** Fetches the exact invitation to verify a callback. */
    public Call<Invitation> get(UUID enrollmentId) {
        return api.get(path + "/" + enrollmentId,
                Decoder.model(Invitation.class).requiring(invite -> enrollmentId.equals(invite.agentEnrollmentId())));
    }

    /** Iterates over all invitations, fetching pages on demand. */
    public Pager<Invitation> all() {
        return new Pager<>(50, this::list);
    }

    /** Fetches the first page. */
    public Call<Page<Invitation>> list() {
        return list(50, null);
    }

    /** Fetches a page with the opaque cursor from the previous page. */
    public Call<Page<Invitation>> list(int limit, @Nullable String cursor) {
        return api.get(path + Wire.page(limit, cursor), Decoder.page("data", Invitation.class));
    }

    /** Cancels an unused link. */
    public Call<@Nullable Void> revoke(UUID enrollmentId) {
        return api.revoke(path + "/" + enrollmentId);
    }
}
