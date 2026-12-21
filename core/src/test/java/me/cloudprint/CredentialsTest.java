package me.cloudprint;

import static me.cloudprint.MockApi.respond;
import static me.cloudprint.Schema.ID;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CredentialsTest {
    @Test
    void bearerDoesNotAcquireOrRetryTokensAndKeepsAccountsSeparate() throws Exception {
        var requests = new CopyOnWriteArrayList<String>();
        try (var server = new MockApi(exchange -> {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            requests.add(auth);
            if ("Bearer first".equals(auth)) {
                assertEquals("/api/v1/print-jobs", exchange.getRequestURI().getPath());
                assertEquals("invoice-1", exchange.getRequestHeaders().getFirst("Idempotency-Key"));
                respond(exchange, 401, "{\"error\":\"invalid_token\"}");
            } else {
                assertEquals("/api/v1/printers", exchange.getRequestURI().getPath());
                respond(exchange, 200, "{\"printers\":[],\"next_cursor\":null}");
            }
        }); var sdk = server.builder().build()) {
            var first = sdk.bearer("first");
            var second = sdk.bearer("second-._~+/==");
            assertFalse(first.toString().contains("first"));
            second.printers().execute();
            var write = first.print(ID, Document.id(ID), "invoice-1");
            var error = assertThrows(ApiException.class, write::execute);
            assertEquals(401, error.status());
            assertEquals("invalid_token", error.error());
            second.printers().execute();
            assertEquals(List.of("Bearer second-._~+/==", "Bearer first", "Bearer second-._~+/=="), requests);
        }
    }

    @Test
    void validatesOpaqueBearerWithoutEchoingTheInput() {
        try (var sdk = CloudPrint.create()) {
            for (String value : List.of("", "Bearer private", "private\r\nX: value", "private=other", "private\t")) {
                var error = assertThrows(IllegalArgumentException.class, () -> sdk.bearer(value));
                assertFalse(error.toString().contains("private"));
            }
        }
    }

    @Test
    void signingFailuresNeverReachTheNetworkOrExposeProviderDiagnostics() throws Exception {
        var key = (RSAPublicKey) MockApi.keys().getPublic();
        try (var server = new MockApi(exchange -> fail("Unexpected request")); var sdk = server.builder().build()) {
            List<Rs256Signer> signers = List.of(
                    input -> { throw new IOException("private"); },
                    input -> new byte[256],
                    input -> new byte[0]);
            for (var signer : signers) {
                var app = sdk.application("app", "key", key, signer);
                var error = assertThrows(IllegalStateException.class, app.usage()::execute);
                assertFalse(error.toString().contains("private"));
                assertNull(error.getCause());
            }
            var cancelled = sdk.application("app", "key", key, input -> {
                throw new CancellationException("private");
            });
            assertFalse(assertThrows(CancellationException.class,
                    cancelled.usage()::execute).toString().contains("private"));
            var interrupted = sdk.application("app", "key", key, input -> {
                throw new InterruptedException("private");
            });
            try {
                assertThrows(CancellationException.class, interrupted.usage()::execute);
                assertTrue(Thread.currentThread().isInterrupted());
            } finally {
                Thread.interrupted();
            }
            assertThrows(IllegalArgumentException.class, () -> sdk.application(" ", "key", key, input -> input));
        }
    }

    private static byte[] sign(KeyPair pair, byte[] input) throws Exception {
        var signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(pair.getPrivate());
        signature.update(input);
        return signature.sign();
    }

    @Test
    void validSignatureCannotOverrideInterruption() throws Exception {
        var keys = MockApi.keys();
        var signer = new Signer("app", "key", (RSAPublicKey) keys.getPublic(), input -> {
            byte[] signature = sign(keys, input);
            Thread.currentThread().interrupt();
            return signature;
        });
        try {
            assertThrows(CancellationException.class, () -> signer.assertion("audience"));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void cancellingWhileProviderSwallowsInterruptStillDiscardsItsSignature() throws Exception {
        var keys = MockApi.keys();
        var started = new CountDownLatch(1);
        var signer = new Signer("app", "key", (RSAPublicKey) keys.getPublic(), input -> {
            byte[] signature = sign(keys, input);
            started.countDown();
            try {
                Thread.sleep(5000);
            } catch (InterruptedException ignored) {
                // A provider can swallow interruption and still return valid bytes.
            }
            return signature;
        });
        var call = new FutureTask<>(() -> assertThrows(CancellationException.class,
                () -> signer.assertion("audience")));
        var worker = Thread.startVirtualThread(call);
        assertTrue(started.await(3, TimeUnit.SECONDS));
        worker.interrupt();
        call.get(2, TimeUnit.SECONDS);
    }

    @Test
    void wrongSuccessStatusDoesNotTriggerAnotherWrite() throws Exception {
        var count = new AtomicInteger();
        var job = new Schema().response("PrintJob");
        try (var server = new MockApi(exchange -> {
            count.incrementAndGet();
            respond(exchange, 200, job);
        }); var sdk = server.builder().build()) {
            var print = sdk.bearer("demo").print(ID, Document.id(ID), "key");
            var error = assertThrows(InvalidResponseException.class, print::execute);
            assertEquals("server-id", error.requestId());
            assertEquals(1, count.get());
        }
    }

    @Test
    void invalidInstallationPermissionsAreNotCollapsedToValidGrants() throws Exception {
        var token = Wire.JSON.readTree(new Schema().response("IssuedInstallationAccessToken")).asObject();
        token.putArray("permissions").add("printers:read").add("printers:read");
        try (var server = new MockApi(exchange -> respond(exchange, 200, token.toString()));
             var sdk = server.builder().build()) {
            var client = MockApi.application(sdk, MockApi.keys()).installation(ID);
            assertThrows(InvalidResponseException.class, client.accessToken()::execute);
        }
    }

    @Test
    void expiredSignatureIsDiscardedWithoutSigningAgain() throws Exception {
        var keys = MockApi.keys();
        var elapsed = new AtomicInteger();
        var signer = new Signer("app", "key", (RSAPublicKey) keys.getPublic(), input -> {
            elapsed.addAndGet(120);
            return sign(keys, input);
        });
        assertThrows(IllegalStateException.class,
                () -> signer.assertion("audience", () -> Instant.ofEpochSecond(elapsed.get())));
        assertEquals(120, elapsed.get());
    }

    @Test
    void evictedInstallationMustAcquireFreshCredentials() throws Exception {
        var count = new AtomicInteger();
        String response = new Schema().response("IssuedInstallationAccessToken");
        try (var server = new MockApi(exchange -> {
            count.incrementAndGet();
            respond(exchange, 200, response);
        }); var sdk = server.builder().build()) {
            var app = MockApi.application(sdk, MockApi.keys());
            app.installation(ID).accessToken().execute();
            for (int i = 1; i <= 256; i++) {
                app.installation(new java.util.UUID(0, i));
            }
            app.installation(ID).accessToken().execute();
            assertEquals(2, count.get());
        }
    }
}
