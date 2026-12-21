# Install the CloudPrint SDK

Use JDK 21 or later. From the [SDK checkout](https://github.com/cloudprint-me/cloudprint-java/blob/main/README.md#install), run `./mvnw clean install` (Windows `mvnw.cmd clean install`). This installs both artifacts and their parent POM in your local Maven repository.

## Maven

Include one dependency. Kotlin applications can replace `cloudprint-java` with `cloudprint-kotlin`, which includes the core transitively.

```xml
<dependency>
  <groupId>me.cloudprint</groupId>
  <artifactId>cloudprint-java</artifactId>
  <version>0.1.0</version>
</dependency>
```

## Gradle Kotlin DSL

Restrict local resolution to the SDK group.

```kotlin
repositories {
    mavenLocal { content { includeGroup("me.cloudprint") } }
    mavenCentral()
}
dependencies {
    implementation("me.cloudprint:cloudprint-java:0.1.0")
    // For coroutines replace the above with implementation("me.cloudprint:cloudprint-kotlin:0.1.0")
}
```

Target JVM 21 and use Kotlin 2.4.21 for the Kotlin examples. The Java artifact has no Kotlin, coroutine or Spring dependency.

Java 21 supports [virtual threads](https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html) and a [closeable JDK HTTP client](https://docs.oracle.com/en/java/javase/21/docs/api/java.net.http/java/net/http/HttpClient.html). Reuse a client across requests to share connections. The Java module uses Jackson 3 and [JSpecify nullability](https://kotlinlang.org/docs/java-interop.html#jspecify-support). The Kotlin module supports [interruptible I/O](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/run-interruptible.html) in coroutines.

Try [listing your printers](https://github.com/cloudprint-me/cloudprint-java/blob/main/README.md#list-your-printers).
