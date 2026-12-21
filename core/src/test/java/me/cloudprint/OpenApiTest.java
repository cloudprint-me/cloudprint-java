package me.cloudprint;

import static java.nio.charset.StandardCharsets.UTF_8;
import static me.cloudprint.MockApi.respond;
import static me.cloudprint.Schema.ID;
import static me.cloudprint.Wire.JSON;
import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpExchange;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

class OpenApiTest {
    private static final String CURSOR = "next/+ =";
    private static final Set<Permission> READ = Set.of(Permission.PRINTERS_READ);
    private final Schema schema;
    private final Map<String, JsonNode> routes;
    private final Set<String> seen = ConcurrentHashMap.newKeySet();
    private final Set<String> assertions = ConcurrentHashMap.newKeySet();
    private final KeyPair pair;

    OpenApiTest() throws Exception {
        schema = new Schema();
        routes = schema.routes();
        pair = MockApi.keys();
    }

    @Test
    void allOperationsAndEveryLifecycleAction(@TempDir Path temp) throws Exception {
        try (var server = new MockApi(this::handle); var sdk = server.builder().build()) {
            var client = sdk.account("shop", "a +&=", READ);
            assertEquals(READ, client.accessToken().execute().permissions());
            assertEquals(ID, client.me().execute().accountId());
            var agent = client.agents(5, CURSOR).execute().items().getFirst();
            assertNotNull(agent.update().status());
            var printers = client.printers(5, CURSOR).execute();
            assertEquals(CURSOR, printers.nextCursor());
            var printer = printers.items().getFirst();
            assertEquals(RawLanguage.TSPL, printer.capabilities().languageProfiles().getFirst().language());
            assertEquals(203, printer.endpoint().defaultMediaProfile().dpi());
            assertFalse(printer.statusEvidence().reasons().isEmpty());
            assertThrows(UnsupportedOperationException.class, printers.items()::clear);

            Path label = Files.writeString(temp.resolve("label.zpl"), "^XA^XZ");
            var document = client.upload(label, RawLanguage.ZPL).execute();
            assertEquals(RawLanguage.ZPL, document.documentRawLanguage());
            var options = PrintOptions.builder().copies(2).intent(PrintIntent.SHIPPING_LABEL)
                    .mediaMm(58.5, 40).dpi(203).orientation(Orientation.PORTRAIT)
                    .colorMode(ColorMode.MONOCHROME).duplexMode(DuplexMode.SIMPLEX)
                    .scaleMode(ScaleMode.FIT).offsetsMm(-0.5, 1.25).marginsMm(1, 2, 3, 4).build();
            var stored = client.print(ID, Document.id(document.documentId()), "existing", options).execute();
            assertEquals(RawLanguage.ZPL, stored.documentRawLanguage());
            assertEquals(new BigDecimal("1.25"), stored.offsetXMm());
            client.print(ID, Document.file(label, RawLanguage.ZPL), "file", options).execute();
            var job = client.print(ID, Document.base64("JVBERg=="), "pdf", options).execute();
            assertEquals(DocumentFormat.PDF, job.documentFormat());
            client.print(ID, Document.url(URI.create("https://cdn.example/a.pdf")), "url", options).execute();
            assertEquals(job, client.job(job.printJobId()).execute());
            assertEquals(job, client.jobs(5, CURSOR).execute().items().getFirst());

            var app = MockApi.application(sdk, pair);
            var onboarding = new Onboarding(URI.create("https://example.org/cb?tenant=1"), "state-1");
            var accounts = app.managedAccounts();
            var created = accounts.create("shop/1", "Warehouse", onboarding, "new", READ);
            var account = created.execute();
            assertEquals(account, created.execute());
            assertEquals(Schema.LINK, account.agentOnboardingUrl().toString());
            assertFalse(account.toString().contains("private"));
            assertTrue(accounts.get(ID).execute().isReadyToPrint());
            accounts.list(5, ID.toString()).execute();
            accounts.find("shop/1").execute();
            accounts.suspend(ID).execute();
            accounts.resume(ID).execute();
            accounts.close(ID).execute();
            var links = accounts.invitations(ID);
            var invite = links.create(onboarding, "invite", "Desk", ID).execute();
            assertFalse(invite.toString().contains("private"));
            links.list(5, CURSOR).execute();
            links.get(ID).execute();
            links.revoke(ID).execute();
            accounts.agents(ID).list(5, CURSOR).execute();
            accounts.agents(ID).revoke(ID).execute();
            var period = YearMonth.of(2026, 9);
            assertEquals(period, app.usage(period).execute().period());
            var installed = app.installation(account, READ);
            assertEquals(ID, installed.accessToken().execute().installationId());
            installed.printers(5, CURSOR).execute();
            var identity = installed.me().execute();
            assertEquals(AuthorizationMode.APP_INSTALLATION, identity.authorizationMode());
            assertEquals(ID, identity.installationId());
            assertNull(identity.scopes());
            assertEquals(READ, Set.copyOf(identity.permissions()));

            var catalog = sdk.downloads().releases().execute();
            var installer = catalog.releases().getFirst().installers().getFirst();
            var output = new ByteArrayOutputStream();
            assertEquals(4L, sdk.downloads().download(installer.filename(), output).execute());
            assertArrayEquals(new byte[]{1, 0, 2, 3}, output.toByteArray());
            assertEquals(26, routes.size());
            assertEquals(routes.keySet(), seen);
            String candidate = System.getenv("CLOUDPRINT_OPENAPI");
            if (candidate != null) {
                Files.writeString(Path.of("target/operations.md"),
                        SnapshotTest.render(Files.readAllBytes(Path.of(candidate))));
            }
        }
    }

    @Test
    void externalKeySignsFreshAssertionsForBothApis() throws Exception {
        try (var server = new MockApi(this::handle); var sdk = server.builder().build()) {
            var app = sdk.application("app", "key", (RSAPublicKey) pair.getPublic(), input -> {
                var signature = Signature.getInstance("SHA256withRSA");
                signature.initSign(pair.getPrivate());
                signature.update(input);
                return signature.sign();
            });
            var usage = app.usage(YearMonth.of(2026, 9));
            usage.execute();
            usage.execute();
            var installed = app.installation(ID, READ);
            assertEquals(ID, installed.accessToken().execute().accountId());
            installed.accessToken().execute();
            assertEquals(3, assertions.size());
        }
    }

    private void handle(HttpExchange request) throws Exception {
        String path = request.getRequestURI().getPath();
        String key = request.getRequestMethod() + " " + path;
        var operation = routes.get(key);
        assertNotNull(operation, key);
        boolean first = seen.add(key);
        var headers = request.getRequestHeaders();
        assertEquals("order-1", headers.getFirst("X-Request-Id"));
        String auth = headers.getFirst("Authorization");
        if (operation.path("security").path(0).has("developerApplicationAssertion")) {
            String audiencePath = path.startsWith("/partner-api/") ? "/partner-api/v1" : path;
            verify(auth, "https://public-api.cloudprint.me" + audiencePath);
        } else if (operation.path("security").path(0).has("BearerAuth")) {
            assertEquals("Bearer private-bearer", auth);
        } else {
            assertNull(auth);
        }
        String query = request.getRequestURI().getRawQuery();
        if (operation.get("operationId").stringValue().startsWith("list") && !path.endsWith("releases")) {
            if (path.endsWith("/accounts")) {
                assertEquals(first ? "limit=5&cursor=" + ID : "external_customer_id=shop%2F1", query);
            } else {
                assertEquals("limit=5&cursor=next%2F%2B%20%3D", query);
            }
        } else if (path.endsWith("/usage")) {
            assertEquals("period=2026-09", query);
        } else {
            assertNull(query);
        }
        if (operation.has("requestBody")) {
            verifyBody(request, operation.at("/requestBody/content"));
        }
        JsonNode responses = operation.get("responses");
        if (responses.has("204")) {
            respond(request, 204, "");
            return;
        }
        String status = responses.has("201") && (first || !responses.has("200")) ? "201" : "200";
        var content = responses.required(status).required("content");
        if (content.has("application/octet-stream")) {
            respond(request, 200, "\1\0\2\3");
        } else {
            var sample = JSON.valueToTree(schema.sample(content.required("application/json").required("schema"), ""));
            String printKey = headers.getFirst("Idempotency-Key");
            boolean upload = path.equals("/api/v1/documents");
            if (upload || "existing".equals(printKey) || "file".equals(printKey)) {
                sample.asObject().put("document_format", "raw").put("document_raw_language", "zpl")
                        .put(upload ? "mime_type" : "document_mime_type", "application/vnd.zebra-zpl");
            }
            if (path.endsWith("/accounts") && query != null && query.startsWith("external_customer_id=")) {
                sample.asObject().putNull("next_cursor");
            }
            if (path.equals("/api/v1/me")) {
                var context = sample.asObject();
                if (first) {
                    context.putNull("installation_id");
                    context.remove("application_id");
                    context.remove("application_name");
                    context.remove("permissions");
                } else {
                    context.put("authorization_mode", "app_installation");
                    context.remove("client_app_id");
                    context.remove("client_app_name");
                    context.remove("scopes");
                }
            }
            respond(request, Integer.parseInt(status), JSON.writeValueAsString(sample));
        }
    }

    private void verifyBody(HttpExchange request, JsonNode content) throws Exception {
        String type = content.propertyNames().iterator().next();
        assertTrue(request.getRequestHeaders().getFirst("Content-Type").startsWith(type));
        String text = new String(request.getRequestBody().readAllBytes(), UTF_8);
        if (type.equals("application/x-www-form-urlencoded")) {
            assertEquals("grant_type=client_credentials&client_id=shop&client_secret=a%20%2B%26%3D&scope=printers%3Aread", text);
        } else if (type.equals("multipart/form-data")) {
            assertTrue(text.contains("name=\"file\"; filename=\"label.zpl\""));
            assertTrue(text.contains("\r\n\r\n^XA^XZ\r\n"));
            assertTrue(text.contains("name=\"document_raw_language\"\r\n\r\nzpl"));
        } else {
            var body = JSON.readTree(text);
            var definition = schema.resolve(content.required(type).required("schema"));
            for (JsonNode field : definition.path("required")) {
                assertTrue(body.hasNonNull(field.stringValue()));
            }
            var fields = new HashSet<>(definition.get("properties").propertyNames());
            assertTrue(fields.containsAll(body.propertyNames()));
            String key = request.getRequestHeaders().getFirst("Idempotency-Key");
            if (request.getRequestURI().getPath().startsWith("/developer-api/")) {
                assertNull(key);
                assertEquals(JSON.readTree("{\"permissions\":[\"printers:read\"]}"), body);
            } else if (body.has("agent_onboarding")) {
                assertEquals("https://example.org/cb?tenant=1", body.at("/agent_onboarding/return_uri").stringValue());
                assertEquals("state-1", body.at("/agent_onboarding/state").stringValue());
                if (key.equals("invite")) {
                    assertEquals(ID.toString(), body.get("replaces_enrollment_id").stringValue());
                } else {
                    assertEquals("new", key);
                    assertEquals("printers:read", body.at("/permissions/0").stringValue());
                }
            } else {
                fields.remove("document_filename");
                fields.remove("document_raw_language");
                assertTrue(body.propertyNames().containsAll(fields));
                assertEquals(2, body.get("copies").intValue());
                assertEquals("shipping_label", body.get("intent").stringValue());
                assertEquals(-0.5, body.get("offset_x_mm").doubleValue());
                assertEquals(4, body.get("margin_left_mm").intValue());
                switch (key) {
                    case "existing" -> assertEquals(ID.toString(), body.required("document_id").stringValue());
                    case "url" -> assertEquals("https://cdn.example/a.pdf", body.required("document_url").stringValue());
                    case "pdf" -> assertEquals("JVBERg==", body.required("document_base64").stringValue());
                    case "file" -> {
                        assertEquals("zpl", body.get("document_raw_language").stringValue());
                        assertEquals("XlhBXlha", body.get("document_base64").stringValue());
                    }
                    default -> fail("Unknown print key");
                }
            }
        }
    }

    private void verify(String auth, String audience) throws Exception {
        var claims = MockApi.verifiedClaims(auth, pair.getPublic());
        assertEquals("app", claims.required("iss").stringValue());
        assertEquals("app", claims.required("sub").stringValue());
        assertEquals(audience, claims.required("aud").stringValue());
        assertTrue(assertions.add(claims.required("jti").stringValue()));
        long lifetime = claims.required("exp").longValue() - claims.required("iat").longValue();
        assertTrue(lifetime > 0 && lifetime <= 300);
    }
}
