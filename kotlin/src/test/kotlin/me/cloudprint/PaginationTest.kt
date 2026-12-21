package me.cloudprint

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout

@Timeout(10)
internal class PaginationTest {
    @Test
    fun collectingTheFirstItemDoesNotFetchTheNextPage() = runBlocking {
        val calls = AtomicInteger()
        val pager = Pager<String>(1) { _, cursor ->
            Call {
                calls.incrementAndGet()
                if (cursor == null) Page(listOf("one"), "next") else Page(listOf("two"), null)
            }
        }
        val items = pager.asFlow()
        assertEquals(0, calls.get())
        assertEquals("one", items.first())
        assertEquals(1, calls.get())
        assertEquals(listOf("one", "two"), items.toList())
        assertEquals(3, calls.get())
    }

    @Test
    fun cancellationInterruptsAPendingPage() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        server.createContext("/") { exchange ->
            exchange.use {
                started.complete(Unit)
                release.await(5, TimeUnit.SECONDS)
            }
        }
        server.start()
        try {
            val origin = URI.create("http://127.0.0.1:${server.address.port}")
            CloudPrint.builder().apiOrigin(origin).build().use { sdk ->
                val job = launch { sdk.bearer("demo").allPrinters().asFlow().collect() }
                try {
                    withTimeout(3000) {
                        started.await()
                        job.cancelAndJoin()
                    }
                    assertTrue(job.isCancelled)
                } finally {
                    release.countDown()
                }
            }
        } finally {
            server.stop(0)
        }
    }
}
