<a href="https://cloudprint.me/"><img src="https://raw.githubusercontent.com/cloudprint-me/.github/main/assets/logo.svg" alt="CloudPrint" width="56" height="56"></a>

# CloudPrint for Java and Kotlin

[![CI](https://github.com/cloudprint-me/cloudprint-java/actions/workflows/ci.yml/badge.svg?branch=main&event=push)](https://github.com/cloudprint-me/cloudprint-java/actions/workflows/ci.yml?query=branch%3Amain) ![Java 21+](https://img.shields.io/badge/Java-21%2B-blue) [![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](https://github.com/cloudprint-me/cloudprint-java/blob/main/LICENSE)
[![Coverage 94.92%](https://img.shields.io/badge/coverage-94.92%25-blue)](https://github.com/cloudprint-me/cloudprint-java/actions/workflows/ci.yml?query=branch%3Amain)

Print PDFs, labels and receipts from a JVM server. CloudPrint Agent runs on the computer connected to the printer. The optional Kotlin library adds coroutines and a print settings builder.

[Documentation](https://cloudprint.me/docs/) · [API reference](https://cloudprint.me/docs/api/v1/) · [Account](https://my.cloudprint.me/) · [Examples](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/README.md)

![Your server sends a job to the CloudPrint API. CloudPrint Agent delivers it to the printer.](https://raw.githubusercontent.com/cloudprint-me/.github/main/assets/print-flow.jpg)

## Install

Use JDK 21 or later. Install both libraries in your local Maven repository.

```sh
git clone --depth 1 https://github.com/cloudprint-me/cloudprint-java.git
cd cloudprint-java
./mvnw clean install
```

On Windows use `mvnw.cmd`. [Add the Java or Kotlin dependency to your Maven or Gradle project](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/installation.md).

## List your printers

1. [Connect CloudPrint Agent](https://cloudprint.me/docs/getting-started/) on a computer that can already print.
2. [Create an Account API Client](https://cloudprint.me/docs/api/authentication/) with `printers:read`. Set `CLOUDPRINT_CLIENT_ID` and `CLOUDPRINT_CLIENT_SECRET` on your server. Keep them out of source control and logs.
3. Run either command from the SDK directory. Both list printer IDs and statuses without printing.

![Install CloudPrint Agent, link the computer to your account and select a printer.](https://raw.githubusercontent.com/cloudprint-me/.github/main/assets/agent-setup.jpg)

```sh
# Java
./mvnw -f examples/pom.xml compile exec:java -Dexec.mainClass=Printers
# Kotlin
./mvnw -f examples/pom.xml compile exec:exec -Dexec.executable=java "-Dexec.args=-cp %classpath PrintersKt"
```

<details>
<summary>Java example</summary>

Save as `Printers.java`.

```java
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
            System.out.println(printer.printerId() + " " + printer.status());
        }
    }
}
```

</details>

<details>
<summary>Kotlin example</summary>

Save as `Printers.kt`. Use `await()` for an individual call and `asFlow()` to collect pages.

```kotlin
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
    client.allPrinters().asFlow().collect { println("${it.printerId} ${it.status}") }
}
```

</details>

## Print a PDF

Grant `documents:write` and `print_jobs:write`. Set `CLOUDPRINT_PRINTER_ID` to an online printer ID and `CLOUDPRINT_DOCUMENT` to the absolute path of a small PDF. Generate and save a unique `CLOUDPRINT_PRINT_KEY` for this job.

**Check the printer and file before using `--send`.** This command submits a real print job.

```sh
./mvnw -f examples/pom.xml compile exec:java -Dexec.mainClass=Print "-Dexec.args=--send pdf"
```

Save the job ID and [check its status](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/README.md#read-only-requests). A timeout can leave the outcome unknown. Retry only with identical input and the original key. For HTTP 429, respect `Retry-After`.

## Guides

- [Print labels, upload documents and adjust print settings](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#documents-and-settings)
- [Handle errors, timeouts and retries](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#lifetime-and-failures)
- [Connect customer accounts with the Developer Platform](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/developer-platform.md)
- [Provision Managed Accounts and invite computers](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/developer-platform.md#managed-accounts)
- [Browse all SDK operations](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#api-guide)

[Report a bug or suggest a feature](https://github.com/cloudprint-me/cloudprint-java/issues) · [Report a security issue privately](https://github.com/cloudprint-me/.github/blob/main/SECURITY.md)

## License

The CloudPrint SDK is available under the [MIT License](https://github.com/cloudprint-me/cloudprint-java/blob/main/LICENSE).
The Apache Maven Wrapper scripts are distributed under the [Apache License 2.0](https://github.com/cloudprint-me/cloudprint-java/blob/main/.mvn/wrapper/LICENSE).
See the [Maven Wrapper notices](https://github.com/cloudprint-me/cloudprint-java/blob/main/.mvn/wrapper/NOTICE).
