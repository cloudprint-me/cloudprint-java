import me.cloudprint.CloudPrint
import me.cloudprint.Permission
import me.cloudprint.PrintClient
import me.cloudprint.asFlow

suspend fun main() {
    CloudPrint.create().use { sdk ->
        val client = sdk.account(
            required("CLOUDPRINT_CLIENT_ID"),
            required("CLOUDPRINT_CLIENT_SECRET"),
            setOf(Permission.PRINTERS_READ)
        )
        listPrinters(client)
    }
}

private fun required(name: String): String =
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: error("Set $name")

suspend fun listPrinters(client: PrintClient) {
    client.allPrinters().asFlow().collect { println("${it.printerId} ${it.status} ${it.agentStatus}") }
}
