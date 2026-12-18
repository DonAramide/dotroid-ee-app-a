# App A Kotlin Integration Guide

## Gradle (local Maven from this bundle)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        maven { url = uri("path/to/e2e-handover/maven") }
        google()
        mavenCentral()
    }
}

// app/build.gradle.kts
dependencies {
    implementation("com.dotroid.ee:ee-payment-api:0.5.0-e32")
    implementation("com.dotroid.ee:ee-payment-client:0.5.0-e32")
    implementation("com.dotroid.ee:ee-ipc-api:0.5.0-e32")
    implementation("com.dotroid.ee:ee-ipc-client:0.5.0-e32")
}
```

## Flat AAR alternative

```kotlin
repositories { flatDir { dirs("libs") } }
dependencies {
    implementation(name = "ee-payment-api", ext = "aar")
    implementation(name = "ee-payment-client", ext = "aar")
    implementation(name = "ee-ipc-api", ext = "aar")
    implementation(name = "ee-ipc-client", ext = "aar")
}
```

## Minimal payment bind

```kotlin
val client = PaymentClient(context, PaymentClientConfig(
    expectedPackage = "com.dotroid.ee",
    expectedCertSha256Pins = setOf(/* App B signer SHA-256 */),
))
client.connect()
val info = client.getServiceInfo()
// submit / status / replay / createProductUiLaunchDescriptor("SETTINGS"|"UPDATES")
```

## Entry plane

```kotlin
val ipc = EeIpcClient(AndroidEeServiceConnector(context))
```

Do not depend on private `ee-app` modules.
