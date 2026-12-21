import me.cloudprint.CloudPrint;
import me.cloudprint.Permission;
import me.cloudprint.PrintClient;
import java.util.Map;
import java.util.Set;

public class Printers {
    public static void main(String[] args) {
        try (var sdk = CloudPrint.create()) {
            var client = sdk.account(required(System.getenv(), "CLOUDPRINT_CLIENT_ID"),
                    required(System.getenv(), "CLOUDPRINT_CLIENT_SECRET"), Set.of(Permission.PRINTERS_READ));
            list(client);
        }
    }

    static String required(Map<String, String> env, String name) {
        String value = env.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Set " + name);
        }
        return value;
    }

    static void list(PrintClient client) {
        for (var printer : client.allPrinters()) {
            System.out.printf("%s %s %s%n", printer.printerId(), printer.status(), printer.agentStatus());
        }
    }
}
