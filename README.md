<a href="https://cloudprint.me/"><img src="https://raw.githubusercontent.com/cloudprint-me/.github/main/assets/logo.svg" alt="CloudPrint" width="56" height="56"></a>

# CloudPrint SDK for Java and Kotlin

[![Release](https://img.shields.io/github/v/release/cloudprint-me/cloudprint-java)](https://central.sonatype.com/artifact/me.cloudprint/cloudprint-java)
![Java 21+](https://img.shields.io/badge/Java-21%2B-blue)
![Kotlin 2.4.21](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF)
[![CI](https://github.com/cloudprint-me/cloudprint-java/actions/workflows/ci.yml/badge.svg?branch=main&event=push)](https://github.com/cloudprint-me/cloudprint-java/actions/workflows/ci.yml?query=branch%3Amain)
[![Coverage 94.92%](https://img.shields.io/badge/coverage-94.92%25-blue)](https://github.com/cloudprint-me/cloudprint-java/actions/workflows/ci.yml?query=branch%3Amain)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](https://github.com/cloudprint-me/cloudprint-java/blob/main/LICENSE)

The official Java and Kotlin SDK for [CloudPrint](https://cloudprint.me/).

Print PDFs, ZPL shipping labels and receipts on local printers from your JVM application. Use the Java client on its own or add Kotlin coroutines and flows.

[Documentation](https://cloudprint.me/docs/) · [API Reference](https://cloudprint.me/docs/api/v1/) · [Examples](https://github.com/cloudprint-me/cloudprint-java/tree/main/examples)

## Install

Requires JDK 21 or later. Choose one dependency. The Kotlin module includes the Java client.

### Maven

For Kotlin, replace `cloudprint-java` with `cloudprint-kotlin`.

```xml
<dependency>
  <groupId>me.cloudprint</groupId>
  <artifactId>cloudprint-java</artifactId>
  <version>0.1.0</version>
</dependency>
```

### Gradle Kotlin DSL

```kotlin
repositories {
    mavenCentral()
}
dependencies {
    implementation("me.cloudprint:cloudprint-java:0.1.0")
    // For Kotlin, use this instead of the Java dependency
    // implementation("me.cloudprint:cloudprint-kotlin:0.1.0")
}
```

## Getting started

[Connect a printer](https://cloudprint.me/docs/getting-started/) using CloudPrint Agent and [create an Account API Client](https://cloudprint.me/docs/api/authentication/) in your CloudPrint account.

Set `CLOUDPRINT_CLIENT_ID` and `CLOUDPRINT_CLIENT_SECRET` on your server. Keep credentials out of source control and logs. The SDK obtains and renews access tokens automatically.

Grant and request only the scopes you need. Listing printers requires just `printers:read`.

| Scope | SDK permission | Purpose |
| --- | --- | --- |
| `printers:read` | `PRINTERS_READ` | List printers |
| `documents:write` | `DOCUMENTS_WRITE` | Upload or submit new documents |
| `print_jobs:write` | `PRINT_JOBS_WRITE` | Submit print jobs |
| `print_jobs:read` | `PRINT_JOBS_READ` | Check job status |

## Usage

### List your printers

[Run the Java or Kotlin examples](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/README.md#read-only-requests) without printing.

<details>
<summary>Java · Printers.java</summary>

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
            System.out.printf("%s %s %s%n", printer.printerId(), printer.status(), printer.agentStatus());
        }
    }
}
```

</details>

<details>
<summary>Kotlin · Printers.kt</summary>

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
    client.allPrinters().asFlow().collect { println("${it.printerId} ${it.status} ${it.agentStatus}") }
}
```

</details>

Choose a printer whose status and agent status are both `ONLINE`. Use its UUID as `printerId`. For printing, add `Permission.DOCUMENTS_WRITE` and `Permission.PRINT_JOBS_WRITE` to the permission set in `sdk.account`. Add `Permission.PRINT_JOBS_READ` to check a job.

Pass the same `client` to the methods below inside the Java `try` or Kotlin `use` block. See [Jobs.java](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/java/Jobs.java) and [Jobs.kt](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/kotlin/Jobs.kt) for imports.

**Each of the next four examples submits a real print job when called.** Check the printer and document first. Run only the example you need and replace its sample key with a unique key saved for your job.

### Print a PDF

Pass `Path.of("invoice.pdf")` as `pdf`. For large documents, [upload the file first](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#documents-and-settings) and print by document ID.

```java
static PrintJob printPdf(PrintClient client, UUID printerId, Path pdf) {
    return client.print(printerId, Document.file(pdf), "invoice-1042").execute();
}
```

```kotlin
suspend fun printPdf(client: PrintClient, printerId: UUID, pdf: Path): PrintJob =
    client.print(printerId, Document.file(pdf), "invoice-1042").await()
```

### Print from a URL

Pass a public HTTPS URI as `pdfUrl`. CloudPrint must be able to download the PDF over port 443 without signing in.

```java
static PrintJob printUrl(PrintClient client, UUID printerId, URI pdfUrl) {
    return client.print(printerId, Document.url(pdfUrl), "invoice-1043").execute();
}
```

```kotlin
suspend fun printUrl(client: PrintClient, printerId: UUID, pdfUrl: URI): PrintJob =
    client.print(printerId, Document.url(pdfUrl), "invoice-1043").await()
```

### Print a shipping label

Use the UUID of a ZPL label printer as `labelPrinterId` and pass `Path.of("label.zpl")` as `zpl`. Check the printer's language profiles and RAW passthrough support first.

```java
static PrintJob printLabel(PrintClient client, UUID labelPrinterId, Path zpl) {
    var label = Document.file(zpl, RawLanguage.ZPL);
    return client.print(labelPrinterId, label, "label-1042").execute();
}
```

```kotlin
suspend fun printLabel(client: PrintClient, labelPrinterId: UUID, zpl: Path): PrintJob {
    val label = Document.file(zpl, RawLanguage.ZPL)
    return client.print(labelPrinterId, label, "label-1042").await()
}
```

CloudPrint supports RAW printing with ZPL, TSPL, CPCL and ESC/POS.

### Configure print options

Print two copies of the invoice in a single job.

```java
static PrintJob printTwoCopies(PrintClient client, UUID printerId, Path pdf) {
    var options = PrintOptions.builder().copies(2).build();
    return client.print(printerId, Document.file(pdf), "invoice-1044", options).execute();
}
```

```kotlin
suspend fun printTwoCopies(client: PrintClient, printerId: UUID, pdf: Path): PrintJob {
    val options = printOptions { copies(2) }
    return client.print(printerId, Document.file(pdf), "invoice-1044", options).await()
}
```

[Print options](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#documents-and-settings) include paper size, resolution, orientation, duplex printing, margins and scaling.

### Check job status

Save the returned `job.printJobId()` in Java or `job.printJobId` in Kotlin. Pass that UUID as `jobId` to check progress without submitting the job again.

```java
static PrintJobStatus status(PrintClient client, UUID jobId) {
    return client.job(jobId).execute().status();
}
```

```kotlin
suspend fun status(client: PrintClient, jobId: UUID): PrintJobStatus =
    client.job(jobId).await().status
```

| SDK status | API value | Meaning |
| --- | --- | --- |
| `PENDING` | `pending` | Waiting for CloudPrint Agent |
| `RESERVED` | `reserved` | An agent has claimed the job |
| `PRINTING` | `printing` | The agent is processing the job |
| `PRINTED` | `printed` | The operating system's print queue accepted the job |
| `FAILED` | `failed` | Printing failed |
| `CANCELLED` | `cancelled` | The job was cancelled |

A `printed` status does not confirm physical output.

## Error handling

For an HTTP error, log the status and request ID when available. Rethrow the exception so the caller can decide how to respond.

```java
static PrintJob getJob(PrintClient client, UUID jobId) {
    try {
        return client.job(jobId).execute();
    } catch (ApiException error) {
        System.err.printf("CloudPrint HTTP %d, request ID %s%n", error.status(), error.requestId());
        throw error;
    }
}
```

```kotlin
suspend fun getJob(client: PrintClient, jobId: UUID): PrintJob =
    try {
        client.job(jobId).await()
    } catch (error: ApiException) {
        System.err.println("CloudPrint HTTP ${error.status()}, request ID ${error.requestId()}")
        throw error
    }
```

### Preventing duplicate prints

Save the idempotency key before submitting the job. If the request times out, retry with the **same key, printer, document and options**. Keep file and URL contents unchanged. Use a new key for every intentional reprint.

[Errors, timeouts and retries](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md#lifetime-and-failures)

## Developer Platform

- [Developer Platform](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/developer-platform.md) lets customers authorize your application to print through their existing accounts.
- [Managed Accounts](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/developer-platform.md#managed-accounts) lets your application create customer accounts and invite customers to connect their computers.

## Documentation

- [Getting started](https://cloudprint.me/docs/getting-started/) · [Authentication](https://cloudprint.me/docs/api/authentication/)
- [Installation](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/installation.md) · [Java and Kotlin SDK reference](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/reference.md)
- [API Reference](https://cloudprint.me/docs/api/v1/) · [All SDK operations](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/operations.md)
- [Runnable examples](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/README.md) · [Changelog](https://github.com/cloudprint-me/cloudprint-java/blob/main/CHANGELOG.md)

## Support

[Open an issue](https://github.com/cloudprint-me/cloudprint-java/issues) to report a bug or request a feature. To report a vulnerability privately, follow the [security policy](https://github.com/cloudprint-me/.github/blob/main/SECURITY.md).

## License

[MIT](https://github.com/cloudprint-me/cloudprint-java/blob/main/LICENSE). The Apache Maven Wrapper scripts use the [Apache License 2.0](https://github.com/cloudprint-me/cloudprint-java/blob/main/.mvn/wrapper/LICENSE). See the [Maven Wrapper notices](https://github.com/cloudprint-me/cloudprint-java/blob/main/.mvn/wrapper/NOTICE).
