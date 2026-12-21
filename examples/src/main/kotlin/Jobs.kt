import java.net.URI
import java.nio.file.Path
import java.util.UUID
import me.cloudprint.ApiException
import me.cloudprint.Document
import me.cloudprint.PrintClient
import me.cloudprint.PrintJob
import me.cloudprint.PrintJobStatus
import me.cloudprint.RawLanguage
import me.cloudprint.await
import me.cloudprint.printOptions

// README examples. Replace each sample key with a persisted key for the intended job.
suspend fun printPdf(client: PrintClient, printerId: UUID, pdf: Path): PrintJob =
    client.print(printerId, Document.file(pdf), "invoice-1042").await()

suspend fun printUrl(client: PrintClient, printerId: UUID, pdfUrl: URI): PrintJob =
    client.print(printerId, Document.url(pdfUrl), "invoice-1043").await()

suspend fun printLabel(client: PrintClient, labelPrinterId: UUID, zpl: Path): PrintJob {
    val label = Document.file(zpl, RawLanguage.ZPL)
    return client.print(labelPrinterId, label, "label-1042").await()
}

suspend fun printTwoCopies(client: PrintClient, printerId: UUID, pdf: Path): PrintJob {
    val options = printOptions { copies(2) }
    return client.print(printerId, Document.file(pdf), "invoice-1044", options).await()
}

suspend fun status(client: PrintClient, jobId: UUID): PrintJobStatus =
    client.job(jobId).await().status

suspend fun getJob(client: PrintClient, jobId: UUID): PrintJob =
    try {
        client.job(jobId).await()
    } catch (error: ApiException) {
        System.err.println("CloudPrint HTTP ${error.status()}, request ID ${error.requestId()}")
        throw error
    }
