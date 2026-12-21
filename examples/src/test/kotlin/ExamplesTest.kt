import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import me.cloudprint.ApiException
import me.cloudprint.CloudPrint
import me.cloudprint.PrintJobStatus
import me.cloudprint.RawLanguage
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ExamplesTest {
    private val id = "0198b5c4-5ca1-7000-8000-000000000001"
    private val labelId = "0198b5c4-5ca1-7000-8000-000000000003"
    private val printKeys = CopyOnWriteArrayList<String>()
    private val requestedScopes = CopyOnWriteArrayList<String>()
    private val requests = CopyOnWriteArrayList<String>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val sdk = CloudPrint.builder().apiOrigin(URI.create("http://127.0.0.1:${server.address.port}")).build()

    init {
        server.createContext("/") { exchange ->
            exchange.use {
                val route = "${it.requestMethod} ${it.requestURI.path}"
                requests.add(route)
                if (route.startsWith("POST /api/v1/print-jobs")) {
                    printKeys.add(it.requestHeaders.getFirst("Idempotency-Key"))
                }
                val body = it.requestBody.readAllBytes().decodeToString()
                val (status, json) = when (route) {
                    "POST /oauth/token" -> {
                        val scope = URLDecoder.decode(body.substringAfter("&scope=", ""), Charsets.UTF_8)
                        requestedScopes.add(scope)
                        val granted = scope.ifEmpty { "printers:read" }
                        200 to """{"access_token":"sample","token_type":"Bearer","expires_in":900,"scope":"$granted"}"""
                    }
                    "POST /developer-api/v1/app-installations/$id/access-tokens" -> 200 to """
                        {"access_token":"sample","token_type":"Bearer","expires_in":900,"installation_id":"$id",
                         "account_id":"$id","permissions":["printers:read"]}
                    """
                    "GET /api/v1/printers" -> 200 to """{"printers":[],"next_cursor":null}"""
                    "GET /api/v1/print-jobs/$id" -> 200 to job()
                    "POST /api/v1/print-jobs/from-base64" -> {
                        val format = if (body.contains("XlhBXlha")) "raw" else "pdf"
                        val printer = if (format == "raw") labelId else id
                        val copies = if (body.contains("\"copies\":2")) 2 else 1
                        if (body.contains("\"printer_id\":\"$printer\"") &&
                            body.contains("\"document_format\":\"$format\"") &&
                            (format == "pdf" || body.contains("\"document_raw_language\":\"zpl\""))) {
                            201 to job(format, printer, copies)
                        } else 422 to "{}"
                    }
                    "POST /api/v1/print-jobs/from-url" -> {
                        if (body.contains("\"document_url\":\"https://cdn.example/invoice.pdf\"")) {
                            201 to job()
                        } else 422 to "{}"
                    }
                    "POST /api/v1/print-jobs" -> 409 to """{"error":"conflict"}"""
                    "GET /partner-api/v1/usage" -> 200 to """
                        {"period":"2026-09","starts_at":"2026-09-01T00:00:00Z","ends_at":"2026-10-01T00:00:00Z",
                         "managed_accounts":1,"active_agents":1,"print_jobs":2}
                    """
                    "GET /partner-api/v1/accounts" -> 200 to """{"data":[],"next_cursor":null}"""
                    "GET /partner-api/v1/accounts/$id/agent-enrollments/$id" -> 200 to """
                        {"agent_enrollment_id":"$id","agent_id":"$id","name":"Desk","status":"claimed",
                         "expires_at":"2026-09-02T00:00:00Z","created_at":"2026-09-01T00:00:00Z",
                         "claimed_at":"2026-09-01T00:01:00Z","revoked_at":null}
                    """
                    "GET /partner-api/v1/accounts/$id" -> 200 to """
                        {"relationship_id":"$id","developer_account_id":"$id","cloudprint_account_id":"$id",
                         "external_customer_id":"sample","name":"Shop","application_id":"$id","installation_id":"$id",
                         "agent_enrollment_id":"$id","agent_onboarding_url":null,"agent_onboarding_expires_at":null,
                         "onboarding_status":"ready","status":"active","created_at":"2026-09-01T00:00:00Z",
                         "updated_at":"2026-09-01T00:02:00Z","health":{"agent_count":1,"online_agent_count":1,
                         "printer_count":1,"online_printer_count":1,"last_seen_at":"2026-09-01T00:02:00Z"}}
                    """
                    "GET /partner-api/v1/accounts/$id/agents" -> 200 to """
                        {"data":[{"agent_id":"0198b5c4-5ca1-7000-8000-000000000002","name":"Another desk",
                         "status":"online","agent_instance_id":null,"hostname":null,"version":null,
                         "last_seen_at":null,"created_at":null,"revoked_at":null}],"next_cursor":null}
                    """
                    "POST /partner-api/v1/accounts" -> 201 to """
                        {"relationship_id":"$id","developer_account_id":"$id","cloudprint_account_id":"$id",
                         "external_customer_id":"sample","name":"Shop","application_id":"$id","installation_id":"$id",
                         "agent_enrollment_id":"$id","agent_onboarding_url":"https://connect.example/#token=sample",
                         "agent_onboarding_expires_at":"2026-09-02T00:00:00Z","onboarding_status":"waiting_for_agent",
                         "status":"active","created_at":"2026-09-01T00:00:00Z","updated_at":"2026-09-01T00:00:00Z"}
                    """
                    else -> 404 to "{}"
                }
                val bytes = json.toByteArray()
                it.sendResponseHeaders(status, bytes.size.toLong())
                it.responseBody.write(bytes)
            }
        }
        server.start()
    }

    @AfterEach
    fun close() {
        sdk.close()
        server.stop(0)
    }

    @Test
    fun readmeProgramsAreTheCompiledExamples() {
        val readme = Files.readString(Path.of("../README.md")).replace("\r\n", "\n")
        for ((language, ext) in listOf("java" to "java", "kotlin" to "kt")) {
            val snippets = Regex("```$language\n(.*?)```", RegexOption.DOT_MATCHES_ALL)
                .findAll(readme.substringAfter("## Usage\n")).map { it.groupValues[1] }.toList()
            val source = Path.of("src/main/$language")
            assertEquals(7, snippets.size)
            assertEquals(Files.readString(source.resolve("Printers.$ext")).replace("\r\n", "\n"), snippets.first())
            val jobs = Files.readString(source.resolve("Jobs.$ext")).replace("\r\n", "\n")
            val methods = snippets.drop(1).joinToString("\n").trimEnd()
            if (language == "java") {
                assertEquals(jobs.substringAfter("class Jobs {").substringBeforeLast("}").trimIndent(), methods)
            } else {
                assertTrue(jobs.endsWith("$methods\n"))
            }
        }
    }

    @Test
    fun bothQuickstartsListWithoutPrinting() = runBlocking {
        val client = sdk.account("shop", "example")
        Printers.list(client)
        listPrinters(client)
        assertEquals(listOf("POST /oauth/token", "GET /api/v1/printers", "GET /api/v1/printers"), requests)
    }

    @Test
    fun readmeJobsUseTheSelectedPrinterAndOriginalKeys(@TempDir dir: Path) = runBlocking {
        val client = sdk.bearer("demo")
        val printer = UUID.fromString(id)
        val labelPrinter = UUID.fromString(labelId)
        val pdf = Files.writeString(dir.resolve("invoice.pdf"), "sample")
        val zpl = Files.writeString(dir.resolve("label.zpl"), "^XA^XZ")
        val url = URI.create("https://cdn.example/invoice.pdf")

        val javaJob = Jobs.printPdf(client, printer, pdf)
        assertEquals(printer, Jobs.printUrl(client, printer, url).printerId)
        assertEquals(labelPrinter, Jobs.printLabel(client, labelPrinter, zpl).printerId)
        assertEquals(2, Jobs.printTwoCopies(client, printer, pdf).copies)
        assertEquals(PrintJobStatus.PRINTED, Jobs.status(client, javaJob.printJobId))

        val kotlinJob = printPdf(client, printer, pdf)
        assertEquals(printer, printUrl(client, printer, url).printerId)
        assertEquals(labelPrinter, printLabel(client, labelPrinter, zpl).printerId)
        assertEquals(2, printTwoCopies(client, printer, pdf).copies)
        assertEquals(PrintJobStatus.PRINTED, status(client, kotlinJob.printJobId))

        val keys = listOf("invoice-1042", "invoice-1043", "label-1042", "invoice-1044")
        assertEquals(keys + keys, printKeys)
        assertEquals(2, requests.count { it == "POST /api/v1/print-jobs/from-url" })
        assertEquals(2, requests.count { it == "GET /api/v1/print-jobs/$id" })
    }

    @Test
    fun readmeErrorsReachTheCallerWithRequestIds() {
        val client = sdk.bearer("demo")
        val missing = UUID.randomUUID()
        val javaError = assertThrows(ApiException::class.java) { Jobs.getJob(client, missing) }
        val kotlinError = assertThrows(ApiException::class.java) { runBlocking { getJob(client, missing) } }
        for (error in listOf(javaError, kotlinError)) {
            assertEquals(404, error.status())
            assertFalse(error.requestId().isNullOrBlank())
        }
        assertTrue(printKeys.isEmpty())
    }

    @Test
    fun missingVariablesAndReadFailuresAreActionable() {
        val status = listOf("status")
        val missing = assertThrows(IllegalStateException::class.java) {
            Print.request(sdk.bearer("demo"), status, emptyMap())
        }
        assertTrue(missing.message?.contains("CLOUDPRINT_JOB_ID") == true)
        assertTrue(Print.failureMessage(status).contains("job ID"))
        assertTrue(Print.failureMessage(listOf("--send", "pdf")).contains("print key"))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun printExamplesRequestOnlyTheRequiredScopes() {
        val env = mapOf(
            "CLOUDPRINT_CLIENT_ID" to "shop", "CLOUDPRINT_CLIENT_SECRET" to "example",
            "CLOUDPRINT_PRINTER_ID" to id, "CLOUDPRINT_JOB_ID" to id,
            "CLOUDPRINT_DOCUMENT" to "https://cdn.example/invoice.pdf", "CLOUDPRINT_PRINT_KEY" to "invoice"
        )
        fun submit(args: List<String>, variables: Map<String, String> = env) =
            Print.request(Print.account(sdk, args, variables), args, variables).execute()

        for (args in listOf(emptyList(), listOf("url"), listOf("--send"), listOf("status", "url"))) {
            assertThrows(IllegalArgumentException::class.java) { submit(args) }
        }
        assertTrue(requests.isEmpty())
        submit(listOf("status"))
        submit(listOf("--send", "url"))
        val uploaded = env + mapOf("CLOUDPRINT_DOCUMENT" to id, "CLOUDPRINT_PRINT_KEY" to "uploaded")
        val error = assertThrows(ApiException::class.java) { submit(listOf("--send", "id"), uploaded) }
        assertEquals(409, error.status())
        assertEquals(listOf("print_jobs:read", "documents:write print_jobs:write", "print_jobs:write"), requestedScopes)
    }

    @Test
    fun explicitPrintAndReadOnlyStatus(@TempDir dir: Path) = runBlocking {
        val client = sdk.bearer("demo")
        val env = mutableMapOf("CLOUDPRINT_PRINTER_ID" to id, "CLOUDPRINT_JOB_ID" to id)
        assertThrows(IllegalArgumentException::class.java) { Print.request(client, listOf("pdf"), env) }
        assertTrue(requests.isEmpty())
        val sources = mapOf(
            "pdf" to Files.writeString(dir.resolve("invoice.pdf"), "sample").toString(),
            "zpl" to Files.writeString(dir.resolve("label.zpl"), "^XA^XZ").toString(),
            "url" to "https://cdn.example/invoice.pdf"
        )
        env["CLOUDPRINT_DOCUMENT"] = sources.getValue("zpl")
        env["CLOUDPRINT_PRINT_KEY"] = "label"
        assertThrows(IllegalStateException::class.java) { Print.request(client, listOf("--send", "zpl"), env) }
        env["CLOUDPRINT_LABEL_PRINTER_ID"] = labelId
        for ((format, source) in sources) {
            env["CLOUDPRINT_PRINT_KEY"] = "invoice-$format"
            env["CLOUDPRINT_DOCUMENT"] = source
            val result = PrintJobExample.run(client, listOf("--send", format), env)
            assertEquals(id, result.printJobId.toString())
            assertEquals(if (format == "zpl") RawLanguage.ZPL else null, result.documentRawLanguage)
        }
        assertEquals(PrintJobStatus.PRINTED, Print.request(client, listOf("status"), env).execute().status)
        env["CLOUDPRINT_DOCUMENT"] = id
        env["CLOUDPRINT_PRINT_KEY"] = "another"
        val error = assertThrows(ApiException::class.java) {
            Print.request(client, listOf("--send", "id"), env).execute()
        }
        assertEquals(409, error.status())
        assertEquals(5, requests.size)
    }

    @Test
    fun applicationReadsAndProvisioningAreSeparate() {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val app = sdk.application("app", "key", key.private as RSAPrivateKey)
        val env = mapOf(
            "CLOUDPRINT_CUSTOMER_ID" to "sample", "CLOUDPRINT_ACCOUNT_NAME" to "Shop",
            "CLOUDPRINT_PROVISION_KEY" to "sample-key", "CLOUDPRINT_STATE" to "sample-state",
            "CLOUDPRINT_RETURN_URI" to "https://example.org/callback"
        )
        assertThrows(IllegalArgumentException::class.java) { Developer.run(app, emptyList(), env) }
        Developer.run(app, listOf("usage"), env)
        Developer.run(app, listOf("accounts"), env)
        assertTrue(requests.all { it.startsWith("GET ") })
        Developer.run(app, listOf("--create"), env)
        assertEquals(listOf("POST /partner-api/v1/accounts"), requests.filter { it.startsWith("POST ") })
    }

    @Test
    fun anotherOnlineComputerDoesNotConfirmTheClaimedInvitation() {
        val key = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val app = sdk.application("app", "key", key.private as RSAPrivateKey)
        val callback = URI.create("https://example.org/cb?state=demo&result=ready&agent_id=$id")
        val relationship = UUID.fromString(id)
        assertFalse(Developer.ready(app, relationship, UUID.fromString(id), callback, "demo"))
        assertTrue(requests.none { it.startsWith("POST ") }, "Issued a token for an unconfirmed computer")
        assertTrue(requests.contains("GET /partner-api/v1/accounts/$id/agents"))
    }

    private fun job(format: String = "pdf", printer: String = id, copies: Int = 1) = """
        {"print_job_id":"$id","document_id":"$id","printer_id":"$printer",
         "document_mime_type":"${if (format == "raw") "application/vnd.zebra-zpl" else "application/pdf"}",
         "document_format":"$format","document_raw_language":${if (format == "raw") "\"zpl\"" else "null"},
         "status":"printed","copies":$copies,"intent":"invoice","color_mode":"default",
         "duplex_mode":"default","scale_mode":"none","orientation":"default","offset_x_mm":0,"offset_y_mm":0,
         "margin_left_mm":0,"margin_top_mm":0,"margin_right_mm":0,"margin_bottom_mm":0,"created_at":"2026-09-01T00:00:00Z"}
    """
}
