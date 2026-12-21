# Install the CloudPrint SDK

Use JDK 21 or later. Add one dependency with Maven or Gradle, or [build from source](https://github.com/cloudprint-me/cloudprint-java/blob/main/docs/installation.md#build-from-source).

Both modules share the same version. The public API may change between 0.x releases. Pin the version you use and review the [changelog](https://github.com/cloudprint-me/cloudprint-java/blob/main/CHANGELOG.md) before upgrading.

## Maven

Add the Java dependency to your application POM. For Kotlin, replace `cloudprint-java` with `cloudprint-kotlin`. It includes the Java client transitively.

```xml
<dependency>
  <groupId>me.cloudprint</groupId>
  <artifactId>cloudprint-java</artifactId>
  <version>0.1.0</version>
</dependency>
```

## Gradle Kotlin DSL

For Maven Central, use the following configuration in `build.gradle.kts`. If you built from source, use the repository configuration in the next section instead.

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

## Build from source

```sh
git clone --depth 1 https://github.com/cloudprint-me/cloudprint-java.git
cd cloudprint-java
./mvnw clean install
```

On Windows use `mvnw.cmd clean install`. This installs the parent POM, Java client and Kotlin extensions in your local Maven repository. Use the version in the checkout's root POM.

Maven checks the local repository automatically. In Gradle, keep the dependency above and use these repositories to resolve only the SDK group locally.

```kotlin
repositories {
    mavenLocal { content { includeGroup("me.cloudprint") } }
    mavenCentral()
}
```

## JVM and Kotlin versions

Target JVM 21 and use Kotlin 2.4.21 for the Kotlin examples. The Java artifact has no Kotlin, coroutine or Spring dependency.

Java 21 supports [virtual threads](https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html) and a [closeable JDK HTTP client](https://docs.oracle.com/en/java/javase/21/docs/api/java.net.http/java/net/http/HttpClient.html). Reuse a client across requests to share connections. The Java module uses Jackson 3 and [JSpecify nullability](https://kotlinlang.org/docs/java-interop.html#jspecify-support). The Kotlin module supports [interruptible I/O](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/run-interruptible.html) in coroutines.

## Connect a printer

![Install CloudPrint Agent, link the computer to your account and select a printer.](https://raw.githubusercontent.com/cloudprint-me/.github/main/assets/agent-setup.jpg)

[Set up CloudPrint Agent](https://cloudprint.me/docs/getting-started/) on the computer that can already print. Create an [Account API Client](https://cloudprint.me/docs/api/authentication/) with `printers:read` and store its credentials on your server.

Try [listing your printers](https://github.com/cloudprint-me/cloudprint-java/blob/main/README.md#list-your-printers).
