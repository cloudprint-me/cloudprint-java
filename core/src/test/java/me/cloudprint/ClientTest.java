package me.cloudprint;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static me.cloudprint.MockApi.respond;
import static me.cloudprint.Schema.ID;
import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(15)
class ClientTest {
    private static final String TOKEN = """
            {"access_token":"sensitive","expires_in":3600,"token_type":"Bearer","scope":"printers:read"}
            """;
    private static final String EMPTY = "{\"printers\":[],\"next_cursor\":null}";

    @ParameterizedTest
    @ValueSource(strings = {"status", "document_id", "document_mime_type"})
    void rejectsMalformedJobFields(String field) throws Exception {
        var job = Wire.JSON.readTree(new Schema().response("PrintJob")).asObject();
        switch (field) {
            case "status" -> job.put(field, 3);
            case "document_id" -> job.put(field, "AAAAAAAAAAAAAAAAAAAAAA==");
            case "document_mime_type" -> job.put(field, false);
            default -> fail();
        }
        try (var server = new MockApi(exchange -> respond(exchange, 200,
                exchange.getRequestURI().getPath().equals("/oauth/token") ? TOKEN : job.toString()));
             var sdk = server.builder().build()) {
            var call = sdk.account("shop", "secret").job(ID);
            assertEquals("server-id", assertThrows(InvalidResponseException.class, call::execute).requestId());
        }
    }

    @Test
    void rejectsOrdinalPermissionsBeforeCaching() throws Exception {
        var body = Wire.JSON.readTree(new Schema().response("IssuedInstallationAccessToken")).asObject();
        body.putArray("permissions").add(3);
        try (var server = new MockApi(exchange -> respond(exchange, 200, body.toString()));
             var sdk = server.builder().build()) {
            var app = MockApi.application(sdk, MockApi.keys());
            var client = app.installation(ID, Set.of(Permission.PRINT_JOBS_WRITE));
            assertThrows(InvalidResponseException.class, client.accessToken()::execute);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"token_type", "access_token", "expires_in", "scope"})
    void rejectedCredentialsAreNeverCachedOrForwarded(String field) throws Exception {
        var invalid = Wire.JSON.readTree(TOKEN).asObject();
        switch (field) {
            case "token_type" -> invalid.put(field, "Basic");
            case "access_token" -> invalid.put(field, "sensitive\r\nX-Extra: value");
            case "expires_in" -> invalid.put(field, 0);
            case "scope" -> invalid.put(field, "printers:read print_jobs:write");
            default -> fail();
        }
        var issues = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            if (exchange.getRequestURI().getPath().equals("/oauth/token")) {
                respond(exchange, 200, issues.incrementAndGet() == 1 ? invalid.toString() : TOKEN);
            } else {
                assertEquals(2, issues.get());
                assertEquals("Bearer sensitive", exchange.getRequestHeaders().getFirst("Authorization"));
                respond(exchange, 200, EMPTY);
            }
        }); var sdk = server.builder().build()) {
            var client = sdk.account("shop", "secret", Set.of(Permission.PRINTERS_READ));
            var error = assertThrows(InvalidResponseException.class, client.printers()::execute);
            assertEquals("server-id", error.requestId());
            assertFalse(error.toString().contains("sensitive"));
            assertTrue(client.printers().execute().items().isEmpty());
            assertEquals(2, issues.get());
        }
    }

    @Test
    void cancellingWithoutInterruptionLetsRunningOperationFinish() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var finished = new CountDownLatch(1);
        var interrupted = new AtomicBoolean();
        var call = new Call<>(() -> {
            started.countDown();
            try {
                release.await(5, SECONDS);
            } catch (InterruptedException stopped) {
                interrupted.set(true);
            } finally {
                finished.countDown();
            }
            return 1;
        });
        var result = call.submit();
        assertTrue(started.await(2, SECONDS));
        assertTrue(result.cancel(false));
        release.countDown();
        assertTrue(finished.await(2, SECONDS));
        assertFalse(interrupted.get());
        assertTrue(result.isCancelled());
    }

    @Test
    void cancellingAnUploadClosesTheStreamBeforeEof() throws Exception {
        var started = new CountDownLatch(1);
        var closed = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var server = new MockApi(exchange -> {
            if (exchange.getRequestURI().getPath().equals("/oauth/token")) {
                respond(exchange, 200, TOKEN);
            } else {
                release.await(5, SECONDS);
            }
        }); var sdk = server.builder().build()) {
            var client = sdk.account("shop", "secret");
            var call = client.upload("doc.pdf", () -> new InputStream() {
                @Override
                public int read() {
                    return release.getCount() == 0 ? -1 : 0;
                }

                @Override
                public int read(byte[] buffer, int offset, int length) {
                    started.countDown();
                    return release.getCount() == 0 ? -1 : length;
                }

                @Override
                public void close() {
                    closed.countDown();
                    release.countDown();
                }
            }, null);
            var future = call.submit();
            try {
                assertTrue(started.await(3, SECONDS));
                assertTrue(future.cancel(true));
                assertTrue(closed.await(2, SECONDS), "Upload stream was left open on cancellation");
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void managedAccountReadsRequireHealth() throws Exception {
        var schema = new Schema();
        String account = Wire.JSON.readTree(schema.response("PartnerManagedAccount")).asObject()
                .putNull("agent_onboarding_url").toString();
        try (var server = new MockApi(exchange -> {
            if (exchange.getRequestURI().getPath().endsWith("/accounts")) {
                respond(exchange, 200, "{\"data\":[" + account + "],\"next_cursor\":null}");
            } else {
                respond(exchange, 200, account);
            }
        }); var sdk = server.builder().build()) {
            var accounts = MockApi.application(sdk, MockApi.keys()).managedAccounts();
            assertAll(
                    () -> assertThrows(InvalidResponseException.class, accounts.get(ID)::execute),
                    () -> assertThrows(InvalidResponseException.class, accounts.list()::execute),
                    () -> assertThrows(InvalidResponseException.class, accounts.find("shop")::execute));
        }
    }

    @Test
    void callbackAcceptsRepeatedUnrelatedParameters() throws Exception {
        var redirect = URI.create("https://example.org/cb?tag=a&tag=b");
        try (var sdk = CloudPrint.create()) {
            var app = MockApi.application(sdk, MockApi.keys());
            app.authorizationUrl(redirect, "state", Set.of(Permission.PRINTERS_READ));
            new Onboarding(redirect, "state");
        }
        String base = redirect + "&state=state&";
        assertEquals(ID, Callbacks.installation(URI.create(base + "setup_action=installed&installation_id=" + ID),
                "state"));
        assertEquals(ID, Callbacks.onboarding(URI.create(base + "result=ready&agent_id=" + ID), "state"));
        assertThrows(IllegalArgumentException.class,
                () -> Callbacks.onboarding(URI.create(base + "result=expired&result=ready"), "state"));
    }

    @Test
    void redirectLimitsAreInUtf8BytesAndWildcardsAreForbidden() throws Exception {
        try (var sdk = CloudPrint.create()) {
            var app = MockApi.application(sdk, MockApi.keys());
            var wildcard = URI.create("https://example.org/cb/*");
            var tooLong = URI.create("https://example.org/cb/" + "ж".repeat(1024));
            assertAll(
                    () -> assertThrows(IllegalArgumentException.class, () -> new Onboarding(wildcard, "s")),
                    () -> assertThrows(IllegalArgumentException.class,
                            () -> app.authorizationUrl(tooLong, "s", Set.of(Permission.PRINTERS_READ))));
        }
    }

    @Test
    void rejectsNoContentInsteadOfANonNullCatalog() throws Exception {
        try (var server = new MockApi(exchange -> respond(exchange, 204, ""));
             var sdk = server.builder().build()) {
            var failure = assertThrows(InvalidResponseException.class, sdk.downloads().releases()::execute);
            assertEquals("server-id", failure.requestId());
        }
    }

    @Test
    void rejectsInvalidInvitationDestinations() throws Exception {
        String invalid = new Schema().response("PartnerIssuedAgentEnrollment")
                .replace(Schema.LINK, "javascript:private");
        try (var server = new MockApi(exchange -> respond(exchange, 201, invalid));
             var sdk = server.builder().build()) {
            var app = MockApi.application(sdk, MockApi.keys());
            var setup = new Onboarding(URI.create("https://example.org/cb"), Callbacks.newState());
            var call = app.managedAccounts().invitations(ID).create(setup, "invite");
            assertThrows(InvalidResponseException.class, call::execute);
        }
    }

    @Test
    void concurrentLateRejectionsShareOneRefresh() throws Exception {
        var count = new AtomicInteger();
        var old = new CountDownLatch(8);
        var firstRejection = new AtomicInteger();
        var renewed = new CountDownLatch(1);
        try (var server = new MockApi(exchange -> {
            if (exchange.getRequestURI().getPath().equals("/oauth/token")) {
                respond(exchange, 200, TOKEN.replace("sensitive", "token-" + count.incrementAndGet()));
            } else if (exchange.getRequestHeaders().getFirst("Authorization").equals("Bearer token-1")) {
                old.countDown();
                assertTrue(old.await(5, SECONDS));
                if (firstRejection.incrementAndGet() > 1) {
                    assertTrue(renewed.await(5, SECONDS));
                }
                respond(exchange, 401, "{}");
            } else {
                renewed.countDown();
                respond(exchange, 200, EMPTY);
            }
        }); var sdk = server.builder().build()) {
            var client = sdk.account("shop", "secret");
            var calls = IntStream.range(0, 8).mapToObj(i -> client.printers().submit()).toList();
            assertTrue(renewed.await(6, SECONDS));
            for (var call : calls) {
                assertNull(call.get(5, SECONDS).nextCursor());
            }
            assertEquals(2, count.get());
        }
    }

    @Test
    void retriesOnlyOnceAndPreservesBodyAndPrintKey(@TempDir Path temp) throws Exception {
        Path file = Files.writeString(temp.resolve("input.pdf"), "private");
        var bodies = new CopyOnWriteArrayList<byte[]>();
        var tokens = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            if (exchange.getRequestURI().getPath().equals("/oauth/token")) {
                tokens.incrementAndGet();
                respond(exchange, 200, TOKEN);
            } else {
                bodies.add(exchange.getRequestBody().readAllBytes());
                assertEquals("invoice/1", exchange.getRequestHeaders().getFirst("Idempotency-Key"));
                Files.writeString(file, "changed");
                respond(exchange, 401, "");
            }
        }); var sdk = server.builder().build()) {
            var client = sdk.account("shop", "secret");
            var call = client.print(ID, Document.file(file), "invoice/1");
            assertEquals(401, assertThrows(ApiException.class, call::execute).status());
            assertEquals(2, bodies.size());
            assertArrayEquals(bodies.getFirst(), bodies.getLast());
            assertEquals(2, tokens.get());
            assertFalse(client.accessToken().execute().toString().contains("sensitive"));
            assertEquals(3, tokens.get());
        }
    }

    @Test
    void multipartReopensAndClosesStreams() throws Exception {
        var bodies = new CopyOnWriteArrayList<byte[]>();
        var closed = new AtomicInteger();
        String receipt = new Schema().response("UploadedDocument");
        try (var server = new MockApi(exchange -> {
            if (exchange.getRequestURI().getPath().equals("/oauth/token")) {
                respond(exchange, 200, TOKEN);
                return;
            }
            bodies.add(exchange.getRequestBody().readAllBytes());
            if (bodies.size() == 1) {
                respond(exchange, 401, "");
            } else {
                respond(exchange, 201, receipt);
            }
        }); var sdk = server.builder().build()) {
            var client = sdk.account("shop", "secret");
            client.upload("doc.pdf", () -> new ByteArrayInputStream("private".getBytes(UTF_8)) {
                @Override
                public void close() {
                    closed.incrementAndGet();
                }
            }, null).execute();
            assertEquals(2, bodies.size());
            assertTrue(new String(bodies.getLast(), UTF_8).contains("\r\n\r\nprivate\r\n"));
            assertArrayEquals(bodies.getFirst(), bodies.getLast());
            assertEquals(2, closed.get());
        }
    }

    @Test
    void installationCacheIsScopedAndExpiresEarly() throws Exception {
        var requests = new AtomicInteger();
        String token = new Schema().response("IssuedInstallationAccessToken");
        UUID second = UUID.randomUUID();
        try (var server = new MockApi(exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
            String response = exchange.getRequestURI().getPath().contains(second.toString())
                    ? token.replace(ID.toString(), second.toString()) : token;
            if (body.contains("agents:read")) {
                response = response.replace("printers:read", "agents:read");
            }
            respond(exchange, 200, requests.incrementAndGet() == 1 ? response.replace("3600", "10") : response);
        }); var sdk = server.builder().build()) {
            var keys = MockApi.keys();
            var app = MockApi.application(sdk, keys);
            var first = app.installation(ID);
            first.accessToken().execute();
            first.accessToken().execute();
            app.installation(ID).accessToken().execute();
            assertEquals(2, requests.get());
            app.installation(second).accessToken().execute();
            app.installation(ID, Set.of(Permission.PRINTERS_READ)).accessToken().execute();
            app.installation(ID, Set.of(Permission.AGENTS_READ)).accessToken().execute();
            MockApi.application(sdk, keys).installation(ID).accessToken().execute();
            assertEquals(6, requests.get());
        }
    }

    @Test
    void checksInstallationAccountAndGrantsBeforePrinting() throws Exception {
        var schema = new Schema();
        var managed = Wire.JSON.readValue(schema.response("PartnerManagedAccount"), ManagedAccount.class);
        String token = schema.response("IssuedInstallationAccessToken");
        var bodies = List.of(token.replace(ID.toString(), UUID.randomUUID().toString()),
                token.replace("\"account_id\":\"" + ID, "\"account_id\":\"" + UUID.randomUUID()), token);
        var count = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            assertTrue(exchange.getRequestURI().getPath().endsWith("/access-tokens"));
            respond(exchange, 200, bodies.get(count.getAndIncrement()));
        }); var sdk = server.builder().build()) {
            var app = MockApi.application(sdk, MockApi.keys());
            assertThrows(InvalidResponseException.class, app.installation(ID).printers()::execute);
            assertThrows(InvalidResponseException.class, app.installation(managed, null).printers()::execute);
            var restricted = app.installation(ID, Set.of(Permission.AGENTS_READ));
            assertThrows(InvalidResponseException.class, restricted.printers()::execute);
            assertEquals(3, count.get());
        }
    }

    @Test
    void cachedInstallationTokenCannotBypassManagedAccountIdentity() throws Exception {
        var schema = new Schema();
        String token = schema.response("IssuedInstallationAccessToken");
        var account = Wire.JSON.readTree(schema.response("PartnerManagedAccount")).asObject();
        var expected = Wire.JSON.treeToValue(account, ManagedAccount.class);
        account.put("cloudprint_account_id", UUID.randomUUID().toString());
        var other = Wire.JSON.treeToValue(account, ManagedAccount.class);
        var issues = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            assertEquals("/developer-api/v1/app-installations/" + ID + "/access-tokens",
                    exchange.getRequestURI().getPath());
            issues.incrementAndGet();
            respond(exchange, 200, token);
        }); var sdk = server.builder().build()) {
            var app = MockApi.application(sdk, MockApi.keys());
            var client = app.installation(expected);
            assertEquals(ID, client.accessToken().execute().accountId());
            assertThrows(InvalidResponseException.class, app.installation(other).printers()::execute);
            assertEquals(ID, client.accessToken().execute().accountId());
            assertEquals(2, issues.get());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 401, 403, 409, 422, 429, 503})
    void noRedirectsOrImplicitRetriesOnTokenErrors(int status) throws Exception {
        var calls = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            calls.incrementAndGet();
            exchange.getResponseHeaders().set("Retry-After", "0");
            exchange.getResponseHeaders().set("Location", "/elsewhere");
            respond(exchange, status, """
                    {"error":"invalid_request","error_code":"partner.idempotency.conflict",
                    "message":"private","details":{"link":"https://example.org/#token=private"}}
                    """);
        }); var sdk = server.builder().build()) {
            var call = sdk.account("app", "private").printers();
            var error = assertThrows(ApiException.class, call::execute);
            assertEquals(status, error.status());
            assertEquals("invalid_request", error.error());
            assertEquals("partner.idempotency.conflict", error.errorCode());
            assertEquals("0", error.retryAfter());
            assertEquals("server-id", error.requestId());
            assertFalse(error.toString().contains("private"));
            assertNull(error.getCause());
            assertEquals(1, calls.get());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"private", "null", "{}", "{\"printers\":[]}", "{\"printers\":[null],\"next_cursor\":null}",
            "{\"printers\":[{}],\"next_cursor\":null}", "{\"printers\":[],\"next_cursor\":123}",
            "{\"printers\":[],\"next_cursor\":\"\"}", "{\"printers\":[],\"next_cursor\":null} {}"})
    void malformedResponsesCannotTruncateAPage(String invalid) throws Exception {
        try (var server = new MockApi(exchange -> respond(exchange, 200,
                exchange.getRequestURI().getPath().equals("/oauth/token") ? TOKEN : invalid));
             var sdk = server.builder().build()) {
            var client = sdk.account("shop", "private");
            var error = assertThrows(InvalidResponseException.class, client.printers()::execute);
            assertEquals("server-id", error.requestId());
            assertFalse(error.toString().contains("private"));
            assertNull(error.getCause());
        }
    }

    @Test
    void deadlineAppliesAfterHeadersAndBorrowedClientStaysOpen() throws Exception {
        try (var http = HttpClient.newHttpClient(); var server = new MockApi(exchange -> {
            exchange.sendResponseHeaders(200, 30);
            exchange.getResponseBody().flush();
            Thread.sleep(1000);
        })) {
            try (var sdk = server.builder().httpClient(http).timeout(Duration.ofMillis(200)).build()) {
                var call = sdk.downloads().releases();
                assertThrows(TransportException.class, call::execute);
            }
            assertFalse(http.isTerminated());
        }
    }

    @Test
    void preservesHttpDateOnNonJsonResourceErrorWithoutResubmitting() throws Exception {
        var prints = new AtomicInteger();
        String retry = "Wed, 21 Oct 2026 07:28:00 GMT";
        try (var server = new MockApi(exchange -> {
            if (exchange.getRequestURI().getPath().equals("/oauth/token")) {
                respond(exchange, 200, TOKEN);
            } else {
                prints.incrementAndGet();
                exchange.getResponseHeaders().set("Retry-After", retry);
                respond(exchange, 503, "<html>private</html>");
            }
        }); var sdk = server.builder().build()) {
            var call = sdk.account("shop", "secret").print(ID, Document.id(ID), "print");
            var failure = assertThrows(ApiException.class, call::execute);
            assertEquals(503, failure.status());
            assertEquals(retry, failure.retryAfter());
            assertNull(failure.error());
            assertEquals(1, prints.get());
        }
    }

    @Test
    void interruptionDuringAnErrorBodyCancelsTheCall() throws Exception {
        var release = new CountDownLatch(1);
        try (var server = new MockApi(exchange -> {
            exchange.sendResponseHeaders(503, 0);
            exchange.getResponseBody().write('{');
            exchange.getResponseBody().flush();
            release.await(5, SECONDS);
        }); var sdk = server.builder().build()) {
            var call = sdk.bearer("demo").printers();
            var task = new FutureTask<>(() -> {
                assertThrows(CancellationException.class, call::execute);
                return Thread.currentThread().isInterrupted();
            });
            var worker = Thread.startVirtualThread(task);
            try {
                // Wait for the body read. Interrupting before headers exercises a different JDK path.
                long until = System.nanoTime() + SECONDS.toNanos(3);
                while (Stream.of(worker.getStackTrace()).noneMatch(f -> f.getMethodName().equals("readNBytes"))) {
                    assertTrue(System.nanoTime() < until, "Response body read did not start");
                    Thread.sleep(5);
                }
                worker.interrupt();
                assertTrue(task.get(2, SECONDS));
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void cancellationInterruptsBeforeSynchronousCompletionHandlersRun() throws Exception {
        var started = new CountDownLatch(1);
        var stopped = new CountDownLatch(1);
        var result = new Call<>(() -> {
            started.countDown();
            try {
                Thread.sleep(5000);
            } catch (InterruptedException interrupted) {
                stopped.countDown();
            }
            return 1;
        }).submit();
        assertTrue(started.await(2, SECONDS));
        var released = result.handle((value, error) -> {
            assertInstanceOf(CancellationException.class, error);
            try {
                return stopped.await(2, SECONDS);
            } catch (InterruptedException interrupted) {
                throw new AssertionError(interrupted);
            }
        });
        assertTrue(result.cancel(true));
        assertTrue(released.join(), "Cleanup waited for a worker that was not interrupted");
    }

    @Test
    void failedSubmissionPreservesTheApiFailure() throws Exception {
        try (var server = new MockApi(exchange -> respond(exchange, 403, "private"));
             var sdk = server.builder().build()) {
            var result = sdk.bearer("demo").printers().submit();
            var failure = assertThrows(ExecutionException.class, () -> result.get(3, SECONDS));
            var cause = assertInstanceOf(ApiException.class, failure.getCause());
            assertEquals(403, cause.status());
            assertEquals("server-id", cause.requestId());
            assertFalse(failure.toString().contains("private"));
            assertFalse(result.cancel(true));
        }
    }

    @Test
    void cancelInterruptsTheActualWorker() throws Exception {
        var started = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        var call = new Call<>(() -> {
            started.countDown();
            try {
                Thread.sleep(5000);
            } catch (InterruptedException stopped) {
                interrupted.countDown();
            }
            return 1;
        });
        var result = call.submit();
        assertTrue(started.await(1, SECONDS));
        assertTrue(result.cancel(true));
        assertTrue(interrupted.await(1, SECONDS));
    }

    @Test
    void rootPathsAreRejectedBeforeOpeningOrSendingFiles(@TempDir Path temp) throws Exception {
        Path root = temp.toAbsolutePath().getRoot();
        try (var sdk = CloudPrint.create()) {
            var client = sdk.account("shop", "secret");
            assertAll(
                    () -> assertThrows(IllegalArgumentException.class, () -> Document.file(root)),
                    () -> assertThrows(IllegalArgumentException.class, () -> client.upload(root)));
        }
    }

    @Test
    void validationDoesNotSendAndDoesNotIncludeSecrets(@TempDir Path dir) throws Exception {
        try (var server = new MockApi(exchange -> fail("Unexpected request")); var sdk = server.builder().build()) {
            var client = sdk.account("id", "private");
            var source = Document.url(URI.create("https://cdn.example/file?secret=private"));
            assertFalse(source.toString().contains("private"));
            assertThrows(IllegalArgumentException.class, () -> client.print(ID, source, "a b"));
            assertThrows(IllegalArgumentException.class, () -> client.print(ID, source, "a".repeat(129)));
            assertThrows(IllegalArgumentException.class, () -> client.upload("../x", InputStream::nullInputStream, null));
            assertThrows(IllegalArgumentException.class, () -> sdk.downloads().download("..", System.out));
            assertThrows(IllegalArgumentException.class, () -> client.jobs(101, null));
            assertThrows(IllegalArgumentException.class, () -> sdk.account("x", "y", Set.of()));
            assertThrows(IllegalArgumentException.class, () -> CloudPrint.builder().apiOrigin(URI.create("http://x")));
            assertThrows(IllegalArgumentException.class, () -> PrintOptions.builder().mediaMm(10, Double.NaN));
            assertThrows(IllegalArgumentException.class, () -> PrintOptions.builder().dpi(1));
            assertThrows(IllegalArgumentException.class, () -> PrintOptions.builder().copies(100));
            assertThrows(IllegalArgumentException.class, () -> PrintOptions.builder().offsetsMm(0, 2001));
            assertThrows(IllegalArgumentException.class, () -> PrintOptions.builder().marginsMm(-1, 0, 0, 0));
            var missing = client.print(ID, Document.file(dir.resolve("private.pdf")), "one");
            assertFalse(assertThrows(TransportException.class, missing::execute).toString().contains("private"));
        }
    }

    @Test
    void consentAndCallbacks() throws Exception {
        String state = Callbacks.newState();
        assertNotEquals(state, Callbacks.newState());
        try (var sdk = CloudPrint.create()) {
            var app = MockApi.application(sdk, MockApi.keys());
            var uri = app.authorizationUrl(URI.create("https://example.org/cb?tenant=a%2Bb"), state,
                    Set.of(Permission.PRINT_JOBS_WRITE, Permission.PRINTERS_READ));
            assertEquals("https://my.cloudprint.me/app/installations/new?client_id=app"
                    + "&redirect_uri=https%3A%2F%2Fexample.org%2Fcb%3Ftenant%3Da%252Bb&state=" + state
                    + "&permissions=printers%3Aread%20print_jobs%3Awrite", uri.toString());
        }
        String base = "https://example.org/cb?state=" + state + "&";
        for (String action : List.of("installed", "permissions_updated")) {
            assertEquals(ID, Callbacks.installation(URI.create(base + "setup_action=" + action
                    + "&installation_id=" + ID.toString().toUpperCase(java.util.Locale.ROOT)), state));
        }
        assertNull(Callbacks.installation(URI.create(base + "setup_action=cancelled"), state));
        assertNull(Callbacks.onboarding(URI.create(base + "result=expired"), state));
        assertEquals(ID, Callbacks.onboarding(URI.create(base + "result=ready&agent_id=" + ID), state));
        for (String tail : List.of("result=ready&agent_id=1-2-3-4-5", "result=unknown",
                "result=expired&%73tate=other", "result=ready", "result=expired&agent_id=" + ID)) {
            assertThrows(IllegalArgumentException.class, () -> Callbacks.onboarding(URI.create(base + tail), state));
        }
        assertThrows(IllegalArgumentException.class,
                () -> Callbacks.installation(URI.create(base + "setup_action=cancelled"), "other"));
        assertThrows(IllegalArgumentException.class, () -> new Onboarding(URI.create(base), "new"));
        for (String reserved : List.of("agent.id", "state%5B%5D", "%72esult")) {
            URI invalid = URI.create("https://example.org/cb?" + reserved + "=value");
            assertThrows(IllegalArgumentException.class, () -> new Onboarding(invalid, "new"));
        }
        assertThrows(IllegalArgumentException.class, () -> new Onboarding(URI.create("https://x"), "ж".repeat(257)));
    }

    @Test
    void terminalStatuses() {
        assertEquals(Set.of(PrintJobStatus.PRINTED, PrintJobStatus.FAILED, PrintJobStatus.CANCELLED),
                java.util.Arrays.stream(PrintJobStatus.values()).filter(PrintJobStatus::isTerminal)
                        .collect(java.util.stream.Collectors.toSet()));
    }
}
