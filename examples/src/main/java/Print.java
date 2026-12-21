import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import me.cloudprint.ApiException;
import me.cloudprint.Call;
import me.cloudprint.CloudPrint;
import me.cloudprint.CloudPrintException;
import me.cloudprint.Document;
import me.cloudprint.Permission;
import me.cloudprint.PrintClient;
import me.cloudprint.PrintJob;
import me.cloudprint.RawLanguage;

public class Print {
    public static void main(String[] args) {
        try (var sdk = CloudPrint.create()) {
            var arguments = List.of(args);
            var env = System.getenv();
            var job = request(account(sdk, arguments, env), arguments, env).execute();
            System.out.println(job.printJobId() + " " + job.status());
        } catch (ApiException error) {
            System.err.println("HTTP " + error.status() + ", request " + error.requestId());
            if (error.retryAfter() != null) {
                System.err.println("Retry-After " + error.retryAfter());
            }
            throw error;
        } catch (CloudPrintException error) {
            throw new IllegalStateException(failureMessage(List.of(args)));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Check the arguments and environment in examples/README.md");
        }
    }

    static String failureMessage(List<String> args) {
        return args.equals(List.of("status"))
                ? "Could not read the job status. Retry the lookup with the same job ID."
                : "Unknown outcome. Reconcile using the original print key.";
    }

    static PrintClient account(CloudPrint sdk, List<String> args, Map<String, String> env) {
        Set<Permission> scopes;
        if (args.equals(List.of("status"))) {
            scopes = Set.of(Permission.PRINT_JOBS_READ);
        } else if (args.equals(List.of("--send", "id"))) {
            scopes = Set.of(Permission.PRINT_JOBS_WRITE);
        } else {
            scopes = Set.of(Permission.DOCUMENTS_WRITE, Permission.PRINT_JOBS_WRITE);
        }
        return sdk.account(Printers.required(env, "CLOUDPRINT_CLIENT_ID"), Printers.required(env, "CLOUDPRINT_CLIENT_SECRET"), scopes);
    }

    static Call<PrintJob> request(PrintClient client, List<String> args, Map<String, String> env) {
        if (args.equals(List.of("status"))) {
            return client.job(UUID.fromString(Printers.required(env, "CLOUDPRINT_JOB_ID")));
        }
        if (args.size() != 2 || !args.get(0).equals("--send")) {
            throw new IllegalArgumentException("Printing requires --send and a document type");
        }
        String printerVariable = args.get(1).equals("zpl") ? "CLOUDPRINT_LABEL_PRINTER_ID" : "CLOUDPRINT_PRINTER_ID";
        UUID printer = UUID.fromString(Printers.required(env, printerVariable));
        String key = Printers.required(env, "CLOUDPRINT_PRINT_KEY");
        String source = Printers.required(env, "CLOUDPRINT_DOCUMENT");
        Document document = switch (args.get(1)) {
            case "pdf" -> Document.file(Path.of(source));
            case "zpl" -> Document.file(Path.of(source), RawLanguage.ZPL);
            case "url" -> Document.url(URI.create(source));
            case "id" -> Document.id(UUID.fromString(source));
            default -> throw new IllegalArgumentException("Choose pdf, zpl, url or id");
        };
        return client.print(printer, document, key);
    }
}
