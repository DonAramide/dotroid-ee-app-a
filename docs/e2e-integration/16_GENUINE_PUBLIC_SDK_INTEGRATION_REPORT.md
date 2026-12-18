# 16 — Genuine public SDK integration (Phase A1)

**Date:** 2026-12-17  
**Phase:** A1  
**Status:** COMPLETE at compile and unit-test level  
**Runtime Binder:** NOT_RUN  
**Production:** NOT_AUTHORIZED

Reports 00–15 stay the blocked baseline. This report records the resume integration only. No Binder call to App B was executed in this phase.

## Workspace

| Item | Value |
| --- | --- |
| Path | `D:\iips\dotroidEeApp` |
| Remote | `https://github.com/DonAramide/dotroid-ee-app-a.git` |
| Branch | `master` |
| HEAD at evidence write | `300efc79e068d90e24ef036938f64a4137667cfc` |
| Working tree | Dirty. SDK wiring, catalogs, gateway, and `lab_trust.json` are uncommitted. |
| Baseline workspace in reports 00–15 | `C:\dev\dotroid-ee-app-a` at `b9048bf6098cc36ffb1d18c916740d7a9a4a0e7b`. That baseline is unchanged. |

## Bundle verification

| Item | Value |
| --- | --- |
| ZIP | `dist/e2e-handover/dotroid-ee-app-b-integration-bundle.zip` |
| ZIP SHA-256 | `5916d36db01f64753262f0dfc70860db21b083f5896b0b011ac3140ce46a989a` |
| ZIP check | MATCH |
| Internal `SHA256SUMS.txt` | OK=166 FAIL=0 |
| Extracted to | `dist/e2e-handover/extracted/` |
| Source tip | `2c80699` on `feat/ee-payment-engine` |
| `RELEASE_MANIFEST.json` baseline commit | `537c6b39df8c5f86dc0b4317984cd758f8f11d57` (`537c6b3`) |
| Packaging tree | Dirty at packaging. Source tip for this handover is `2c80699`, not the manifest baseline alone. |
| SDK version | `0.5.0-e32` |
| Maven group | `com.dotroid.ee` |
| Packaged App B APK SHA-256 | `7443cdadfdb4124f065d8150d3d2643baeaf9a0f4ea5f20e321087357ffa5d91` |
| Packaged App B signer SHA-256 | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |

`dist/e2e-handover/extracted/trust/APP_B_SIGNER_SHA256.txt` contains the same signer digest.

## Gates recorded in the handover manifest

| Gate | Value |
| --- | --- |
| `PAYMENTS_DISABLED` | `true` |
| `PRODUCTION_QUALIFIED` | `false` |
| `CARD_PRESENT_ENABLED` | `false` |

These gates were not changed. A successful Gradle compile does not open them.

## How App A resolves the SDK

`settings.gradle.kts` resolves Maven from the extracted handover before Google and Maven Central:

```12:14:settings.gradle.kts
        maven {
            url = uri("${rootDir}/dist/e2e-handover/extracted/maven")
        }
```

`:core-ipc` depends on the four public artifacts at `0.5.0-e32`:

```23:26:core-ipc/build.gradle.kts
    implementation("com.dotroid.ee:ee-payment-api:0.5.0-e32")
    implementation("com.dotroid.ee:ee-payment-client:0.5.0-e32")
    implementation("com.dotroid.ee:ee-ipc-api:0.5.0-e32")
    implementation("com.dotroid.ee:ee-ipc-client:0.5.0-e32")
```

| Module | Coordinate | Wired |
| --- | --- | --- |
| ee-payment-api | `com.dotroid.ee:ee-payment-api:0.5.0-e32` | yes |
| ee-payment-client | `com.dotroid.ee:ee-payment-client:0.5.0-e32` | yes |
| ee-ipc-api | `com.dotroid.ee:ee-ipc-api:0.5.0-e32` | yes |
| ee-ipc-client | `com.dotroid.ee:ee-ipc-client:0.5.0-e32` | yes |

`SdkArtifacts.PRESENT` is `true`. Status text records the same bundle prefix `5916d36d…`.

## Gateway replacement

`LabIntegrationGateway` no longer stops the lab path at a missing-artifact result. After the local pin check it constructs:

| Plane | Client |
| --- | --- |
| Payment | `com.dotroid.ee.payment.client.PaymentClient` |
| Configuration | `com.dotroid.ee.payment.client.ConfigurationClient` |
| Entry | `com.dotroid.ee.ipc.client.EeIpcClient` |

`createProductUiLaunchDescriptor` is called through `PaymentClient` for SETTINGS and UPDATES. That code path has not been executed against the device.

## Build evidence

| Check | Result |
| --- | --- |
| `:core-model:testDebugUnitTest` | PASSED |
| `assembleLabDebug` | BUILD SUCCESSFUL |
| Lab APK | `app/build/outputs/apk/lab/debug/app-lab-debug.apk` |
| App A APK SHA-256 | `28c1fbabe1bc7e82727edad1e0cf1190818fd6b91ae1a1a5060041c018d077d6` |
| App A signer SHA-256 (`apksigner`) | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |

The App A lab signer is the same Android Debug key as the handover App B signer on this machine. A shared debug name and digest is a lab observation. It is not production signer isolation.

## Verdict

| Claim | Verdict |
| --- | --- |
| Genuine public SDK compiles into App A | COMPLETE |
| `SdkArtifacts.PRESENT` | `true` |
| Typed clients present in source | COMPLETE |
| Device Binder session | NOT_RUN |
| Production qualification | NOT_AUTHORIZED |
