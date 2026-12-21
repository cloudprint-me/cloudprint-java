package me.cloudprint;

import static me.cloudprint.MockApi.respond;
import static me.cloudprint.Schema.ID;
import static me.cloudprint.Wire.JSON;
import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.YearMonth;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ResponseIdentityTest {
    private static final UUID OTHER = UUID.fromString("0198b5c4-5ca1-7000-8000-000000000002");

    @Test
    void aDifferentRawLanguageIsNeverAcceptedOrResubmitted() throws Exception {
        var schema = new Schema();
        var requests = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            boolean upload = exchange.getRequestURI().getPath().endsWith("/documents");
            var result = JSON.readTree(schema.response(upload ? "UploadedDocument" : "PrintJob")).asObject();
            result.put("document_format", "raw").put("document_raw_language", "tspl");
            respond(exchange, 201, result.toString());
        }); var sdk = server.builder().build()) {
            var client = sdk.bearer("demo");
            var label = Document.base64("XlhBXlha", "label.zpl", RawLanguage.ZPL);
            assertAll(
                    () -> rejects(client.upload("label.zpl", () -> new ByteArrayInputStream(new byte[8]), RawLanguage.ZPL)),
                    () -> rejects(client.print(ID, label, "zpl")),
                    () -> rejects(client.print(ID, Document.url(URI.create("https://cdn.example/a.pdf")), "pdf")),
                    () -> assertEquals(3, requests.get()));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"pdf", "raw"})
    void jobFormatMustAgreeWithItsRawLanguage(String format) throws Exception {
        var job = JSON.readTree(new Schema().response("PrintJob")).asObject();
        job.put("document_format", format);
        job.put("document_raw_language", format.equals("pdf") ? "zpl" : null);
        try (var server = new MockApi(exchange -> respond(exchange, 200, job.toString()));
             var sdk = server.builder().build()) {
            rejects(sdk.bearer("demo").job(ID));
        }
    }

    @Test
    void anotherJobOrPrintTargetIsNeverAcceptedOrResubmitted() throws Exception {
        var job = new Schema().response("PrintJob");
        var requests = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            requests.incrementAndGet();
            respond(exchange, exchange.getRequestMethod().equals("POST") ? 201 : 200, job);
        }); var sdk = server.builder().build()) {
            var client = sdk.bearer("demo");
            assertAll(
                    () -> rejects(client.job(OTHER)),
                    () -> rejects(client.print(OTHER, Document.id(ID), "wrong-printer")),
                    () -> rejects(client.print(ID, Document.id(OTHER), "wrong-document")),
                    () -> assertEquals(3, requests.get()));
        }
    }

    @Test
    void managedOperationsRejectUnrelatedRecords() throws Exception {
        var schema = new Schema();
        try (var server = new MockApi(exchange -> {
            var path = exchange.getRequestURI().getPath();
            if (path.contains("/agent-enrollments/")) {
                respond(exchange, 200, schema.response("PartnerAgentEnrollment"));
            } else if (path.endsWith("/usage")) {
                respond(exchange, 200, schema.response("PartnerUsage"));
            } else if (path.endsWith("/accounts")) {
                respond(exchange, 201, schema.response("PartnerManagedAccount"));
            } else {
                respond(exchange, 200, schema.response("PartnerManagedAccountView"));
            }
        }); var sdk = server.builder().build()) {
            var app = MockApi.application(sdk, MockApi.keys());
            var accounts = app.managedAccounts();
            var onboarding = new Onboarding(URI.create("https://example.org/cb"), "state");
            assertAll(
                    () -> rejects(accounts.get(OTHER)),
                    () -> rejects(accounts.suspend(OTHER)),
                    () -> rejects(accounts.resume(OTHER)),
                    () -> rejects(accounts.close(OTHER)),
                    () -> rejects(accounts.invitations(ID).get(OTHER)),
                    () -> rejects(accounts.create("another", "Shop", onboarding, "key")),
                    () -> rejects(app.usage(YearMonth.of(2026, 8))));
        }
    }

    @Test
    void exactLookupAllowsOnlyZeroOrOneMatchingCustomerAndNoCursor() throws Exception {
        var view = JSON.readTree(new Schema().response("PartnerManagedAccountView")).asObject();
        view.put("external_customer_id", "shop");
        var result = JSON.createObjectNode().putNull("next_cursor");
        var customers = result.putArray("data");
        try (var server = new MockApi(exchange -> respond(exchange, 200, result.toString()));
             var sdk = server.builder().build()) {
            var accounts = MockApi.application(sdk, MockApi.keys()).managedAccounts();
            var lookup = accounts.find(" shop ");
            assertTrue(lookup.execute().items().isEmpty());
            customers.add(view);
            assertEquals(ID, lookup.execute().items().getFirst().relationshipId());
            rejects(accounts.find("another"));
            result.put("next_cursor", ID.toString());
            rejects(lookup);
            result.putNull("next_cursor");
            customers.add(view);
            rejects(lookup);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"installation_id", "account_id", "permissions"})
    void meChecksTheIdentityOfTheTokenUsedForThatRequest(String field) throws Exception {
        var schema = new Schema();
        var context = JSON.readTree(schema.response("ApiClientContext")).asObject();
        context.put("authorization_mode", "app_installation");
        context.remove("client_app_id");
        context.remove("client_app_name");
        context.remove("scopes");
        if (field.equals("permissions")) {
            context.putArray(field).add("agents:read");
        } else {
            context.put(field, OTHER.toString());
        }
        try (var server = new MockApi(exchange -> respond(exchange, 200,
                exchange.getRequestURI().getPath().endsWith("/me")
                        ? context.toString() : schema.response("IssuedInstallationAccessToken")));
             var sdk = server.builder().build()) {
            rejects(MockApi.application(sdk, MockApi.keys()).installation(ID).me());
            assertEquals(AuthorizationMode.APP_INSTALLATION, sdk.bearer("opaque").me().execute().authorizationMode());
        }
    }

    private static void rejects(Call<?> call) {
        var failure = assertThrows(InvalidResponseException.class, call::execute);
        assertEquals("server-id", failure.requestId());
        assertNull(failure.getCause());
        assertFalse(failure.toString().contains("private"));
    }
}
