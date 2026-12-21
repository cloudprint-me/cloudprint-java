package me.cloudprint

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout

@Timeout(10)
internal class CoroutinesTest {
    @Test
    fun printerPageAndOptions() = runBlocking {
        val options: PrintOptions = printOptions {
            copies(2)
            intent(PrintIntent.INVOICE)
        }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val sent = CompletableDeferred<String>()
        server.createContext("/") { exchange ->
            exchange.use {
                if (it.requestURI.path == "/api/v1/print-jobs/from-base64") {
                    sent.complete(it.requestBody.bufferedReader().readText())
                    it.sendResponseHeaders(403, -1)
                    return@createContext
                }
                val json = when (it.requestURI.path) {
                    "/oauth/token" -> """
                        {"access_token":"sample","expires_in":900,"token_type":"Bearer","scope":"printers:read"}
                    """
                    else -> """{"printers":[],"next_cursor":null}"""
                }
                val bytes = json.toByteArray()
                it.sendResponseHeaders(200, bytes.size.toLong())
                it.responseBody.write(bytes)
            }
        }
        server.start()
        try {
            val origin = URI.create("http://127.0.0.1:${server.address.port}")
            CloudPrint.builder().apiOrigin(origin).build().use { sdk ->
                val client: PrintClient.Renewable = sdk.account("shop", "example", setOf(Permission.PRINTERS_READ))
                assertEquals(setOf(Permission.PRINTERS_READ), client.accessToken().await().permissions)
                val page: Page<Printer> = client.printers().await()
                val cursor: String? = page.nextCursor
                assertNull(cursor)
                assertEquals(0, page.items.size)
                val submit: Call<PrintJob> = client.print(UUID.randomUUID(), Document.base64("YQ=="), "key", options)
                try {
                    submit.await()
                    fail<Unit>("Expected insufficient permissions")
                } catch (error: ApiException) {
                    assertEquals(403, error.status())
                }
                val body = sent.await()
                assertTrue(body.contains("\"intent\":\"invoice\""))
                assertTrue(body.contains("\"copies\":2"))
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun revokeReturnsNullForBothAwaitAndSubmit() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use { it.sendResponseHeaders(if (it.requestMethod == "DELETE") 204 else 405, -1) }
        }
        server.start()
        try {
            val origin = URI.create("http://127.0.0.1:${server.address.port}")
            CloudPrint.builder().apiOrigin(origin).build().use { sdk ->
                val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
                val accounts = sdk.application("app", "key", key.private as RSAPrivateKey).managedAccounts()
                val relationship = UUID.randomUUID()
                val revoked: Void? = accounts.invitations(relationship).revoke(UUID.randomUUID()).await()
                assertNull(revoked)
                assertNull(accounts.agents(relationship).revoke(UUID.randomUUID()).submit().get(3, TimeUnit.SECONDS))
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun cancellingAwaitInterruptsTheHttpExchange() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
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
                val job = launch { sdk.downloads().releases().await() }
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
