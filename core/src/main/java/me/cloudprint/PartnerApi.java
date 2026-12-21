package me.cloudprint;

import java.net.http.HttpRequest;
import java.util.Map;
import org.jspecify.annotations.Nullable;

final class PartnerApi {
    private static final String BASE = "/partner-api/v1";
    private final Transport transport;
    private final Signer signer;

    PartnerApi(Transport transport, Signer signer) {
        this.transport = transport;
        this.signer = signer;
    }

    private HttpRequest.Builder request(String path) {
        return transport.request(BASE + path)
                .header("Authorization", "Bearer " + signer.assertion(transport.audience(BASE)));
    }

    <T> Call<T> get(String path, Decoder<T> decoder) {
        return new Call<>(() -> transport.json(request(path), decoder));
    }

    <T> Call<T> create(String path, String key, Map<String, Object> body, Decoder<T> decoder, int... success) {
        Wire.key(key, 200);
        byte[] bytes = Wire.JSON.writeValueAsBytes(body);
        return new Call<>(() -> transport.json(request(path).header("Idempotency-Key", key)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(bytes)),
                decoder, success));
    }

    Call<ManagedAccount> change(String path, Decoder<ManagedAccount> decoder) {
        return new Call<>(() -> transport.json(request(path).POST(HttpRequest.BodyPublishers.noBody()), decoder));
    }

    Call<@Nullable Void> revoke(String path) {
        return new Call<>(() -> {
            transport.delete(request(path));
            return null;
        });
    }
}
