import kotlinx.coroutines.runBlocking
import me.cloudprint.ApiException
import me.cloudprint.CloudPrint
import me.cloudprint.CloudPrintException
import me.cloudprint.PrintClient
import me.cloudprint.PrintJob
import me.cloudprint.await

object PrintJobExample {
    @JvmStatic
    fun main(args: Array<String>) = runBlocking {
        try {
            CloudPrint.create().use { sdk ->
                val arguments = args.toList()
                val env = System.getenv()
                val job = run(Print.account(sdk, arguments, env), arguments, env)
                println("${job.printJobId} ${job.status}")
            }
        } catch (failure: ApiException) {
            failure.retryAfter()?.let { System.err.println("Retry-After $it") }
            System.err.println("HTTP ${failure.status()}, request ${failure.requestId()}")
            throw failure
        } catch (_: CloudPrintException) {
            error(Print.failureMessage(args.toList()))
        } catch (_: IllegalArgumentException) {
            error("Check the arguments and environment in examples/README.md")
        }
    }

    suspend fun run(client: PrintClient, args: List<String>, env: Map<String, String>): PrintJob =
        Print.request(client, args, env).await()
}
