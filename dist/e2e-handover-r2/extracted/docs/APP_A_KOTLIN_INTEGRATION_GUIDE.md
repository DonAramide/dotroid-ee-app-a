# App A Kotlin Integration (r2)

```kotlin
maven { url = uri("<extract>/maven") }
implementation("com.dotroid.ee:ee-payment-api:0.5.1-e32-lab")
implementation("com.dotroid.ee:ee-payment-client:0.5.1-e32-lab")
implementation("com.dotroid.ee:ee-ipc-api:0.5.1-e32-lab")
implementation("com.dotroid.ee:ee-ipc-client:0.5.1-e32-lab")
```

LAB synthetic requires App B built with LAB_SYNTHETIC_EXECUTION_ENABLED and unified trust for com.dotroid.ee.integrationlab.
CONFIG_WRITE is not granted to App A LAB identity.
