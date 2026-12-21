# CloudPrint examples

Use JDK 21 or later. Run commands from the SDK root. The examples build as a separate application against the locally installed artifacts. These two commands run tests with fake credentials and a loopback server.

```sh
./mvnw clean install
./mvnw -f examples/pom.xml clean verify
```

The commands below contact CloudPrint when supplied with your credentials. Supply environment variables from a secret store. Never put tokens, document URLs, state or keys on the command line.

The [Java](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/java/Jobs.java) and [Kotlin](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/kotlin/Jobs.kt) methods in the README use sample keys. The command-line programs below take your key from the environment.

## Read-only requests

Set `CLOUDPRINT_CLIENT_ID` and `CLOUDPRINT_CLIENT_SECRET` for your [Account API Client](https://cloudprint.me/docs/api/authentication/). The first two commands request `printers:read`. The last two request `print_jobs:read` and use the job ID in `CLOUDPRINT_JOB_ID`.

```sh
./mvnw -f examples/pom.xml compile exec:java -Dexec.mainClass=Printers
./mvnw -f examples/pom.xml compile exec:exec -Dexec.executable=java "-Dexec.args=-cp %classpath PrintersKt"
./mvnw -f examples/pom.xml compile exec:java -Dexec.mainClass=Print -Dexec.args=status
./mvnw -f examples/pom.xml compile exec:exec -Dexec.executable=java "-Dexec.args=-cp %classpath PrintJobExample status"
```

[Java](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/java/Print.java) builds a request and handles API errors. [Kotlin](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/kotlin/PrintJob.kt) shares that request builder and awaits the result. If the operation failed after a write, check the original key before considering a retry.

## Send one print

**Each command below submits a real job.** Choose one language and run one command only when you intend to print. Use the same client ID and secret. Grant `print_jobs:write` and, for new content, `documents:write`. Set these variables before using `--send`.

| Variable | Value |
| --- | --- |
| `CLOUDPRINT_PRINTER_ID` | Printer UUID for `pdf`, `url` or `id` |
| `CLOUDPRINT_LABEL_PRINTER_ID` | UUID of a printer with RAW ZPL support for `zpl` |
| `CLOUDPRINT_PRINT_KEY` | A new, persisted idempotency key for this job |
| `CLOUDPRINT_DOCUMENT` | Absolute PDF path for `pdf`, absolute ZPL path for `zpl`, HTTPS PDF URL for `url` or uploaded document UUID for `id` |

**Java**

```sh
./mvnw -f examples/pom.xml compile exec:java -Dexec.mainClass=Print "-Dexec.args=--send pdf"
```

**Kotlin**

```sh
./mvnw -f examples/pom.xml compile exec:exec -Dexec.executable=java "-Dexec.args=-cp %classpath PrintJobExample --send pdf"
```

Replace `pdf` with the selected source type. Keep the same key and identical input for an exact retry. Never reuse that key for a different document.

## Developer application

Set `CLOUDPRINT_APP_ID` to the application client ID, `CLOUDPRINT_KEY_ID` to the registered key ID and `CLOUDPRINT_PRIVATE_KEY_FILE` to a protected PKCS#8 DER file outside this checkout. For an external signer, use the public key overload described in the [SDK guide](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/developer-platform.md).

```sh
./mvnw -f examples/pom.xml compile exec:java -Dexec.mainClass=Developer -Dexec.args=usage
./mvnw -f examples/pom.xml compile exec:java -Dexec.mainClass=Developer -Dexec.args=accounts
```

**Provisioning creates a managed account and an invitation.** To explicitly authorize this action use `-Dexec.args=--create` instead of `usage`. Supply `CLOUDPRINT_CUSTOMER_ID`, `CLOUDPRINT_ACCOUNT_NAME`, registered `CLOUDPRINT_RETURN_URI`, a fresh persisted `CLOUDPRINT_STATE` and a persisted `CLOUDPRINT_PROVISION_KEY`. The command prints only the relationship ID. Use the same input and key for an exact replay.

See [Developer.java](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/java/Developer.java) for consent, identity checks and handling a claimed invitation in a web application. Verify the callback route and atomically consume state for the authenticated customer before using these helpers. Deliver invitation URLs directly to the intended browser with caching disabled.

The readiness check matches the callback to the exact invitation and checks account health. It then verifies that the same computer is still online in the managed agent list before requesting an installation token and looking for an online printer on that computer.
