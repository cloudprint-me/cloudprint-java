package me.cloudprint;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import tools.jackson.databind.JsonNode;

final class MockApi implements AutoCloseable {
    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();

    MockApi(Handler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            try (exchange) {
                try {
                    handler.handle(exchange);
                } catch (Throwable problem) {
                    failure.compareAndSet(null, problem);
                    exchange.sendResponseHeaders(500, -1);
                }
            }
        });
        server.start();
    }

    URI origin() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    CloudPrint.Builder builder() {
        return CloudPrint.builder().apiOrigin(origin()).requestId(() -> "order-1");
    }

    static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(UTF_8);
        exchange.getResponseHeaders().set("X-Request-Id", "server-id");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
    }

    static KeyPair keys() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    static DeveloperApplication application(CloudPrint sdk, KeyPair pair) {
        return sdk.application("app", "key", (RSAPrivateKey) pair.getPrivate());
    }

    static JsonNode verifiedClaims(String auth, PublicKey key) throws Exception {
        assertTrue(auth.startsWith("Bearer "));
        String[] parts = auth.substring(7).split("[.]");
        var decoder = Base64.getUrlDecoder();
        var header = Wire.JSON.readTree(decoder.decode(parts[0]));
        var claims = Wire.JSON.readTree(decoder.decode(parts[1]));
        var verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(key);
        verifier.update((parts[0] + "." + parts[1]).getBytes(UTF_8));
        assertTrue(verifier.verify(decoder.decode(parts[2])));
        assertEquals("RS256", header.required("alg").stringValue());
        assertEquals("key", header.required("kid").stringValue());
        return claims;
    }

    @Override
    public void close() {
        server.stop(0);
        executor.close();
        if (failure.get() != null) {
            throw new AssertionError("Mock handler failed", failure.get());
        }
    }

    interface Handler {
        void handle(HttpExchange exchange) throws Exception;
    }
}
