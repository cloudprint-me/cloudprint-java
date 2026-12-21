import java.net.URI;
import java.nio.file.Path;
import java.util.UUID;
import me.cloudprint.ApiException;
import me.cloudprint.Document;
import me.cloudprint.PrintClient;
import me.cloudprint.PrintJob;
import me.cloudprint.PrintJobStatus;
import me.cloudprint.PrintOptions;
import me.cloudprint.RawLanguage;

// README examples. Replace each sample key with a persisted key for the intended job.
class Jobs {
    static PrintJob printPdf(PrintClient client, UUID printerId, Path pdf) {
        return client.print(printerId, Document.file(pdf), "invoice-1042").execute();
    }

    static PrintJob printUrl(PrintClient client, UUID printerId, URI pdfUrl) {
        return client.print(printerId, Document.url(pdfUrl), "invoice-1043").execute();
    }

    static PrintJob printLabel(PrintClient client, UUID labelPrinterId, Path zpl) {
        var label = Document.file(zpl, RawLanguage.ZPL);
        return client.print(labelPrinterId, label, "label-1042").execute();
    }

    static PrintJob printTwoCopies(PrintClient client, UUID printerId, Path pdf) {
        var options = PrintOptions.builder().copies(2).build();
        return client.print(printerId, Document.file(pdf), "invoice-1044", options).execute();
    }

    static PrintJobStatus status(PrintClient client, UUID jobId) {
        return client.job(jobId).execute().status();
    }

    static PrintJob getJob(PrintClient client, UUID jobId) {
        try {
            return client.job(jobId).execute();
        } catch (ApiException error) {
            System.err.printf("CloudPrint HTTP %d, request ID %s%n", error.status(), error.requestId());
            throw error;
        }
    }
}
