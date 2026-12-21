import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import me.cloudprint.*;

public class Developer {
    private static final Set<Permission> READ = Set.of(Permission.PRINTERS_READ);

    public static void main(String[] args) {
        var env = System.getenv();
        try (var sdk = CloudPrint.create()) {
            byte[] der = Files.readAllBytes(Path.of(Printers.required(env, "CLOUDPRINT_PRIVATE_KEY_FILE")));
            var key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            var app = sdk.application(Printers.required(env, "CLOUDPRINT_APP_ID"), Printers.required(env, "CLOUDPRINT_KEY_ID"), (RSAPrivateKey) key);
            run(app, List.of(args), env);
        } catch (ApiException error) {
            throw new IllegalStateException("HTTP " + error.status() + ", request " + error.requestId());
        } catch (IllegalStateException missing) {
            throw missing;
        } catch (Exception failure) {
            throw new IllegalStateException("Check application credentials and inputs before retrying");
        }
    }

    static void run(DeveloperApplication app, List<String> args, Map<String, String> env) {
        var accounts = app.managedAccounts();
        if (args.equals(List.of("usage"))) {
            System.out.println(app.usage().execute().printJobs());
        } else if (args.equals(List.of("accounts"))) {
            for (var account : accounts.all()) {
                System.out.println(account.relationshipId() + " " + account.status());
            }
        } else if (args.equals(List.of("--create"))) {
            var onboarding = new Onboarding(URI.create(Printers.required(env, "CLOUDPRINT_RETURN_URI")), Printers.required(env, "CLOUDPRINT_STATE"));
            var account = accounts.create(Printers.required(env, "CLOUDPRINT_CUSTOMER_ID"), Printers.required(env, "CLOUDPRINT_ACCOUNT_NAME"),
                    onboarding, Printers.required(env, "CLOUDPRINT_PROVISION_KEY"), READ).execute();
            // In a web app, deliver account.agentOnboardingUrl() only to the intended browser.
            System.out.println(account.relationshipId());
        } else {
            throw new IllegalArgumentException("Choose usage, accounts or --create");
        }
    }

    static URI consent(DeveloperApplication app, URI registeredUri, String savedState) {
        return app.authorizationUrl(registeredUri, savedState, READ);
    }

    static UUID verifyInstallation(DeveloperApplication app, URI callback, String consumedState, UUID expectedAccount) {
        UUID id = Callbacks.installation(callback, consumedState);
        if (id == null) return null;
        var identity = app.installation(id, READ).me().execute();
        if (!expectedAccount.equals(identity.accountId()) || !id.equals(identity.installationId())) {
            throw new IllegalStateException("Unexpected account");
        }
        return id;
    }

    static boolean ready(DeveloperApplication app, UUID relationship, UUID enrollment, URI callback, String state) {
        UUID agent = Callbacks.onboarding(callback, state);
        if (agent == null) return false;
        var accounts = app.managedAccounts();
        var invitation = accounts.invitations(relationship).get(enrollment).execute();
        if (invitation.status() != InvitationStatus.CLAIMED || !agent.equals(invitation.agentId())) return false;
        var account = accounts.get(relationship).execute();
        if (!account.isReadyToPrint()) return false;
        boolean connected = accounts.agents(relationship).all().stream().anyMatch(computer ->
                agent.equals(computer.agentId()) && computer.status() == AgentStatus.ONLINE
                        && computer.revokedAt() == null);
        if (!connected) return false;
        return app.installation(account, READ).allPrinters().stream().anyMatch(printer ->
                agent.equals(printer.agentId()) && printer.agentStatus() == AgentStatus.ONLINE
                        && printer.status() == PrinterStatus.ONLINE);
    }
}
