# 05 — Kotlin project architecture

Package `com.dotroid.ee.integrationlab`. Language Kotlin. UI is XML and ViewBinding. Modules:

- `app` — flavors `demo`, `lab`, `partner`, `untrusted`; navigation host
- `core-model` — money, redaction, precedence, catalogue, coverage
- `core-common` — design tokens and console widgets
- `core-security` — package and certificate inspection
- `core-ipc` — three-plane binder client and qualification runner
- `core-diagnostics` — in-memory allowlisted IPC log
- `core-storage` — Room evidence and DataStore theme
- `feature-*` — Settings, Pay, Updates, explorer, runner, security, reports
- `testing-support` — fixtures for later instrumented tests

Dependency injection is an explicit application graph (`GatewayHost`, `StorageHost`, `DiagnosticHost`). Hilt is not used.

`minSdk` 26, `compileSdk` 35, `targetSdk` 35. Java bytecode target 17. JDK for Gradle is Android Studio's JBR 21 because the machine default JDK is 25.

`demo` never opens a Binder connection. `lab`, `partner`, and `untrusted` use the real bind path and still cannot mark a transaction approved without the SDK.

There is no production flavor and no `INTERNET` permission.
