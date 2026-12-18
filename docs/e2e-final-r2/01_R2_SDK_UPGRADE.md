# 01 — R2 SDK Upgrade to 0.5.1-e32-lab

Date: 2026-12-18
Result: **PASS**

## Changes (commit `85af116` on `r2/final-e2e-qualification`)

| File | Change |
|------|--------|
| `settings.gradle.kts` | Maven repository moved to `dist/e2e-handover-r2/extracted/maven` |
| `core-ipc/build.gradle.kts` | Four coordinates set to `com.dotroid.ee:*:0.5.1-e32-lab` |
| `core-model/.../Identity.kt` | `SdkArtifacts.MAVEN_VERSION` and status text set to 0.5.1-e32-lab / bundle `9c015e1d…` |
| `core-model/.../PublicContractCatalog.kt` | Signature prefix `SDK_0.5.1-e32-lab`; reconciled against commit `1423f8b` |
| `core-ipc/.../LabIntegrationGateway.kt` | `resetConfiguration` now calls `ConfigurationClient.resetConfiguration(scope, reason, expectedVersion)` (closes r1 B-05 `CLIENT_WRAPPER_GAP`) |
| `core-ipc/.../LabIntegrationGateway.kt` | `businessMetadataJson` key `description` changed to `notes`. App B's `SensitiveDataGuard.BUSINESS_METADATA_ALLOWLIST` rejects non-allowlisted keys (observed: `c5:FORBIDDEN_KEY:businessMetadata.description:key_not_allowlisted`). This was an App A contract defect. |
| `app/build.gradle.kts` | Test-only `androidTestImplementation` on `ee-payment-api`/`ee-payment-client` for PAY launch and token-replay tests |
| `app/src/androidTest/.../R2QualificationTest.kt` | New R2 suite (t01–t08) |
| `tools/run_r2_test.ps1` | Runs one R2 test and writes sanitized evidence |

## Contract delta r1 → r2

`contracts/PUBLIC_API_INVENTORY.json` and `contracts/CONFIGURATION_SCHEMA.json` are byte-identical between the r1
and r2 bundles. The AIDL surface did not change; `resetConfiguration` is a client-wrapper addition only.
The r2 inventory still states `mavenCoords …:0.5.0-e32` (App B packaging defect RR-04).

## Build evidence

| Check | Result |
|-------|--------|
| `:core-model:testDebugUnitTest` | 21/21 PASS (`CorePolicyTest`) |
| `assembleLabDebug` / `assembleLabDebugAndroidTest` | BUILD SUCCESSFUL |
| `assembleUntrustedDebug` / `assembleUntrustedDebugAndroidTest` | BUILD SUCCESSFUL |
| App A lab APK signer | `da2fed50…bb1c` (shared Android debug key; lab observation, not signer isolation) |
| Package | `com.dotroid.ee.integrationlab` 1.0.0-lab |

Final APK digests are recorded in the packaging report once the last build is frozen.
