package me.cloudprint;

import static me.cloudprint.MockApi.respond;
import static me.cloudprint.Schema.ID;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class PagerTest {
    @Test
    void iterationIsLazyRepeatableAndStopsWithoutPrefetching() throws Exception {
        var paths = new CopyOnWriteArrayList<String>();
        String job = new Schema().response("PrintJob");
        try (var server = new MockApi(exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            paths.add(query);
            String next = query.contains("cursor") ? "null" : "\"a/+ ?\"";
            respond(exchange, 200, "{\"print_jobs\":[" + job + "],\"next_cursor\":" + next + "}");
        }); var sdk = server.builder().build()) {
            var jobs = sdk.bearer("sample").allJobs().withPageSize(1);
            assertThrows(IllegalArgumentException.class, () -> jobs.withPageSize(0));
            var iterator = jobs.iterator();
            assertTrue(paths.isEmpty());
            assertTrue(iterator.hasNext());
            assertEquals(ID, iterator.next().printJobId());
            assertEquals(List.of("limit=1"), paths);
            assertEquals(1, jobs.stream().limit(1).count());
            assertEquals(2, paths.size());
            assertEquals(2, jobs.stream().count());
            assertEquals(List.of("limit=1", "limit=1", "limit=1", "limit=1&cursor=a%2F%2B%20%3F"), paths);
        }
    }

    @Test
    void emptyPagesAndLongerCursorCyclesDoNotLoopOrExposeCursors() throws Exception {
        var calls = new AtomicInteger();
        try (var server = new MockApi(exchange -> {
            String cursor = List.of("private", "other", "private").get(calls.getAndIncrement());
            respond(exchange, 200, "{\"printers\":[],\"next_cursor\":\"" + cursor + "\"}");
        }); var sdk = server.builder().build()) {
            var pages = sdk.bearer("sample").allPrinters().pages().iterator();
            assertTrue(pages.next().items().isEmpty());
            assertTrue(pages.next().items().isEmpty());
            var error = assertThrows(InvalidResponseException.class, pages::next);
            assertFalse(error.toString().contains("private"));
            assertFalse(pages.hasNext());
            assertThrows(NoSuchElementException.class, pages::next);
            assertEquals(3, calls.get());
        }
    }

    @Test
    void allOtherListsStopAtNullEvenWithEmptyResponses() throws Exception {
        var paths = new CopyOnWriteArrayList<String>();
        try (var server = new MockApi(exchange -> {
            String path = exchange.getRequestURI().toString();
            paths.add(path);
            String field = path.startsWith("/api/") ? "agents" : "data";
            respond(exchange, 200, "{\"" + field + "\":[],\"next_cursor\":null}");
        }); var sdk = server.builder().build()) {
            var accounts = MockApi.application(sdk, MockApi.keys()).managedAccounts();
            assertFalse(sdk.bearer("sample").allAgents().iterator().hasNext());
            assertFalse(accounts.all().iterator().hasNext());
            assertFalse(accounts.invitations(ID).all().iterator().hasNext());
            assertFalse(accounts.agents(ID).all().iterator().hasNext());
            String base = "/partner-api/v1/accounts";
            assertEquals(List.of("/api/v1/agents?limit=50", base + "?limit=50",
                    base + "/" + ID + "/agent-enrollments?limit=50", base + "/" + ID + "/agents?limit=50"), paths);
        }
    }

    @Test
    void invalidAccountCursorFailsOnTheOriginalResponse() throws Exception {
        try (var server = new MockApi(exchange -> respond(exchange, 200,
                "{\"data\":[],\"next_cursor\":\"private\"}")); var sdk = server.builder().build()) {
            var accounts = MockApi.application(sdk, MockApi.keys()).managedAccounts();
            var error = assertThrows(InvalidResponseException.class, accounts.all().iterator()::hasNext);
            assertEquals("server-id", error.requestId());
        }
    }

    @Test
    void interruptionStopsBeforeFetchingTheNextPage() {
        var iterator = new Pager<String>(1, (limit, cursor) -> fail("Unexpected page")).iterator();
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, iterator::hasNext);
        } finally {
            Thread.interrupted();
        }
    }
}
