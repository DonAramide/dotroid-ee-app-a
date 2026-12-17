# 02 — Public SDK export and dependency manifest

**Status:** BLOCKED  
**SdkArtifacts.PRESENT:** remains `false` in `core-model/.../Identity.kt`  
**Reason:** `C:\dev\dotroid-emv-engine` is absent, and no `ee-payment-api`, `ee-payment-client`, `ee-ipc-api`, or `ee-ipc-client` AAR or JAR was found.

App A was not given stub AIDL, guessed Binder transaction codes, or a hand-written client. `LabIntegrationGateway.submit`, `queryStatus`, `cancel`, `replay`, and `invoke` still return `SDK_ARTIFACT_MISSING` without a Binder call.

## Artifacts required from the machine that holds App B

Build these from the authoritative App B modules. Do not recreate them in App A.

| Artifact | Required contents |
| --- | --- |
| `ee-payment-api` | Public payment AIDL, Parcelables, and callback interfaces used by `IPaymentService` |
| `ee-payment-client` | Typed client for bind, submit, status, cancel, replay, and callbacks |
| `ee-ipc-api` | Public entry AIDL for `IEEManager` and `IEntrySession` |
| `ee-ipc-client` | Typed entry client |

Each export must include the source commit, SDK version, protocol version, Android permissions, bind actions, activity launch actions, dependency metadata, and SHA-256 of every file. Do not include signing private keys, production credentials, or App B internal implementation sources beyond the public modules.

## Handover the owner can run on the App B machine

1. Confirm the checkout is the completed payment-engine programme, not an older entry-only branch. Record `git rev-parse --abbrev-ref HEAD`, `git rev-parse HEAD`, and `git status --short`.
2. Build only the existing public modules with that repository's current Gradle tasks. Do not add a new AIDL file for this handover.
3. Copy the resulting AARs or JARs into a folder named `public-sdk`, next to a `SHA256SUMS.txt` and a text file that records the commit and protocol version.
4. Transfer that folder without keystores or production secrets.
5. Place the repository at `C:\dev\dotroid-emv-engine` or drop the artifact folder where this App A build can resolve it.
6. Stop. App A must be changed only after those artifacts compile as real dependencies.

Preferred landing place once the files exist: `C:\dev\dotroid-ee-app-a\dist\public-sdk\`.

## Local distribution state

`dist/public-sdk/` was not created, because there is nothing genuine to publish. `settings.gradle.kts` still resolves Maven Central only. No local Maven repository was fabricated.

## Dependency manifest

| Module | App A compile dependency | On disk | Version | Protocol | Commit |
| --- | --- | --- | --- | --- | --- |
| ee-payment-api | no | missing | — | — | — |
| ee-payment-client | no | missing | — | — | — |
| ee-ipc-api | no | missing | — | — | — |
| ee-ipc-client | no | missing | — | — | — |
