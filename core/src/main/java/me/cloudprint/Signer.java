package me.cloudprint;

import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.InstantSource;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

final class Signer {
    private static final int LIFETIME_SECONDS = 120;
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private final String clientId;
    private final String header;
    private final Rs256Signer operation;

    Signer(String clientId, String keyId, RSAPrivateKey key) {
        this(clientId, keyId, key.getModulus().bitLength(), input -> {
            var signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(key);
            signer.update(input);
            return signer.sign();
        });
    }

    Signer(String clientId, String keyId, RSAPublicKey key, Rs256Signer external) {
        this(clientId, keyId, key.getModulus().bitLength(), input -> {
            var verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key);
            verifier.update(input);
            byte[] signature = externalSignature(external, input);
            if (!verifier.verify(signature)) {
                throw new IllegalStateException();
            }
            return signature;
        });
        Objects.requireNonNull(external);
    }

    private Signer(String clientId, String keyId, int bits, Rs256Signer operation) {
        if (bits < 2048 || clientId.isBlank() || keyId.isBlank()) {
            throw new IllegalArgumentException("Provide client ID, key ID and an RSA key of at least 2048 bits");
        }
        this.clientId = clientId;
        this.header = encode(Map.of("alg", "RS256", "kid", keyId));
        this.operation = operation;
    }

    String clientId() {
        return clientId;
    }

    String assertion(String audience) {
        return assertion(audience, InstantSource.system());
    }

    String assertion(String audience, InstantSource clock) {
        checkInterrupted();
        long issued = clock.instant().getEpochSecond();
        long expires = issued + LIFETIME_SECONDS;
        String unsigned = header + "." + encode(Map.of(
                "iss", clientId, "sub", clientId, "aud", audience,
                "iat", issued, "exp", expires, "jti", UUID.randomUUID().toString()));
        byte[] signature;
        try {
            signature = operation.sign(unsigned.getBytes(StandardCharsets.US_ASCII));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Application signing interrupted");
        } catch (CancellationException cancelled) {
            throw new CancellationException("Application signing cancelled");
        } catch (Exception failure) {
            checkInterrupted();
            throw new IllegalStateException("Unable to sign the application assertion");
        }
        checkInterrupted();
        if (clock.instant().getEpochSecond() >= expires) {
            throw new IllegalStateException("Application assertion expired during signing");
        }
        return unsigned + "." + BASE64.encodeToString(signature);
    }

    private static byte[] externalSignature(Rs256Signer signer, byte[] input) throws Exception {
        // Keep cancellation on the waiting thread even when the provider clears its interrupt flag.
        var task = new FutureTask<>(() -> {
            byte[] signature = signer.sign(input);
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException();
            }
            return signature.clone();
        });
        Thread.startVirtualThread(task);
        try {
            return task.get(LIFETIME_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof InterruptedException) {
                throw new InterruptedException();
            }
            if (failed.getCause() instanceof CancellationException) {
                throw new CancellationException();
            }
            throw failed;
        } finally {
            task.cancel(true);
        }
    }

    private static void checkInterrupted() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Application signing interrupted");
        }
    }

    private static String encode(Map<String, ?> claims) {
        return BASE64.encodeToString(Wire.JSON.writeValueAsBytes(claims));
    }
}
