# Java and Kotlin SDK reference

## Documents and settings

![Your server sends a job to the CloudPrint API. CloudPrint Agent delivers it to the printer.](https://raw.githubusercontent.com/cloudprint-me/.github/main/assets/print-flow.jpg)

Use [Print.java](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/java/Print.java) or [PrintJob.kt](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/kotlin/PrintJob.kt) to submit a job or read its status. The command-line examples require `--send` for every print. Choose an online printer and persist a new idempotency key before each intended job. Request `print_jobs:write` for submission, `documents:write` for new content and `print_jobs:read` for status.

| Source | Java and Kotlin |
| --- | --- |
| Small PDF | `Document.file(path)` |
| RAW label | `Document.file(path, RawLanguage.ZPL)` |
| Base64 without a data URI prefix | `Document.base64(content)` |
| Public HTTPS URL | `Document.url(uri)` |
| Uploaded document | `Document.id(documentId)` |

Pass the document to `client.print(printerId, document, key)`. Calls are lazy. Java uses `execute()` or `submit()`, Kotlin uses `await()`. Save the returned job ID and read `client.job(jobId)` to check progress. Printed means handoff to the operating system queue. Physical output can still fail.

Local files are read once per execution for Base64 printing. For large files, stream a multipart upload with `client.upload(path)`, persist the document ID, then print by ID. With `upload(filename, streamSupplier, language)`, return a new stream positioned at byte zero on each invocation. The SDK closes the streams. Keep files and remote content stable across retries.

RAW supports ZPL, TSPL, CPCL and ESC/POS. Omit the language for PDF. Uploads and inline prints reject responses with an unexpected document format or printer language. A print may already have reached the queue, so keep its original key. Check printer capabilities and media profiles before setting copies, intent, color, duplex, paper size, DPI, orientation, scaling, offsets or margins. Pass settings as the fourth argument to `print`. Build them with `PrintOptions.builder().copies(2).build()` in Java or `printOptions { copies(2) }` in Kotlin.

## Authentication and pagination

Use `PrintClient` for code that lists printers or submits jobs. Both `sdk.account(...)` with [OAuth client credentials](https://cloudprint.me/docs/api/authentication/) and `app.installation(...)` return a `PrintClient.Renewable`. Reuse it across calls for automatic renewal. Only this type exposes `accessToken()` for callers that need the issued token and its grants.

To use an existing token, pass its raw value to `sdk.bearer(token)`. This isolated `PrintClient` makes no token requests and returns a 401 immediately. Replace it when you obtain a new token.

Use `allPrinters()`, `allAgents()`, `allJobs()` and `all()` on managed lists. Use `withPageSize(25)` to change the page size or `pages()` to iterate page by page. A Java loop, sequential stream or Kotlin flow starts a fresh traversal and fetches each page on demand. Break the loop, call `findFirst()` or collect only the records you need with `take(n)`. Cancelling a coroutine interrupts the HTTP call. Repeated cursors stop traversal with `InvalidResponseException`.

## API guide

See [all operations and success codes](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/operations.md) and the [interactive API reference](https://cloudprint.me/docs/api/v1/).

| Handle | Operations |
| --- | --- |
| `sdk.account(id, secret[, scopes])` or `app.installation(id[, grants])` | `accessToken`, `me`, `agents`, `printers`, `upload`, `print`, `jobs`, `job` |
| `sdk.bearer(token)` | Same Print API operations except token issuance |
| `sdk.application(id, keyId, privateKey)` or `sdk.application(id, keyId, publicKey, signer)` | `authorizationUrl`, `installation`, `managedAccounts`, `usage()`, `usage(YearMonth)` |
| `app.managedAccounts()` | `create`, `list`, `find(externalCustomerId)`, `get`, `suspend`, `resume`, `close`, `invitations`, `agents` |
| `accounts.invitations(relationshipId)` | `create`, `get`, `list`, `revoke` |
| `accounts.agents(relationshipId)` | `list`, `revoke` |
| `sdk.downloads()` | `releases()`, `download(filename, outputStream)` |

Manual calls to `list`, `printers`, `jobs` and `agents` retrieve one page. Pass a limit from 1 to 100 and the previous cursor until it is null. Use exact customer lookup without a cursor. Installer downloads require no credentials. Keep the output open while downloading, close it yourself, discard partial files and verify size and SHA-256 against the catalog before use.

## Lifetime and failures

- Reuse one `CloudPrint` per configuration. Finish all calls before closing it. The default JDK client has a 5-second connect timeout. `builder().timeout(Duration)` sets the per-attempt HTTP deadline (60 seconds by default). Keep file and stream I/O responsive. The SDK cannot interrupt arbitrary blocking code in a supplied stream.
- `builder().httpClient(http)` borrows a trusted JDK client. Configure its connect timeout. Disable redirects, cookies and authenticators. The caller closes it.
- Set origins only in trusted server configuration. Never accept them from end users. A gateway configured with `builder().apiOrigin(uri)` receives JWTs and access tokens. API and Account origins require HTTPS except on loopback for local testing.
- Changing `apiOrigin` only changes routing. Developer Application JWTs use `https://public-api.cloudprint.me` as the default `aud` origin. For an independent environment, set `builder().audienceOrigin(uri)` to its HTTPS origin and use its signing keys. The SDK appends `/partner-api/v1` for Managed Accounts or the full installation token path.
- Reuse each account handle for coordinated renewal. Each application keeps up to 256 recently used installation handles, separated by installation, expected account and permission set. Credentials never cross application handles. Omit scopes only if all effective grants are intended. Tokens with 30 seconds or less remaining are renewed on the next call.
- Save a unique key for every intended print or provisioning action. Use 1–128 visible ASCII characters without spaces for prints and up to 200 for managed writes. After a Print API 401 with renewable credentials the SDK invalidates that exact token and retries once with the same key and repeatable body. Other HTTP failures are surfaced immediately.
- `ApiException` exposes `status()`, `error()`, `errorCode()`, `requestId()` and `retryAfter()`. Respect Retry-After on 429. Use bounded backoff on 503. Investigate 409 and fix invalid input on 422. `InvalidResponseException` signals an unreadable or inconsistent reply. JSON responses are limited to 16 MiB. `TransportException` may mean an unknown outcome. All extend `CloudPrintException`. A failed future wraps the cause when joined. [Print.java](https://github.com/cloudprint-me/cloudprint-java/blob/main/examples/src/main/java/Print.java) shows how to report a failed request without exposing its contents.
- `cancel(true)` on the original future and coroutine cancellation request interruption. Calling `cancel(false)` lets a running operation continue. The server may already have processed the operation. Only retry with identical input and the original key. Never log wire bodies, URLs, credentials, assertion data, SDK objects or callback parameters. Disable HTTP wire tracing. Use only a safe correlation ID and status for diagnostics.
