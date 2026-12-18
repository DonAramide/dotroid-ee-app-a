# 21 — Three-plane Binder session (resume)

**Date:** 2026-12-17  
**Device:** Topwise MP45P HE8558H000567  
**Status:** CONNECTED (3/3 planes) after entry-format trust rebuild; earlier pipe-format session was PARTIALLY_CONNECTED  
**Displayed connection enum (latest):** CONNECTED  
**Production:** NOT_AUTHORIZED

Reports 00–20 stay as written. Report 04 remains the blocked baseline (all three planes false, no typed client). This report records the later on-device sessions after the genuine SDK was wired and App B was updated in place.

A payment or configuration bind is plane connectivity. It is not mutual durable payment-caller authentication (B-02 still open). Entry authorization succeeded only after rebuilding App B with `HalTrustConfigParser` format `package=sha256`.

## What was installed before the probe

| Item | Evidence |
| --- | --- |
| App B package | `com.dotroid.ee`, version `0.5.0-e32` |
| First in-place update | Handover APK SHA-256 `7443cdadfdb4124f065d8150d3d2643baeaf9a0f4ea5f20e321087357ffa5d91` MATCH |
| Second in-place update | Trust-provisioned debug rebuild, same signer. File SHA-256 of that rebuild was not captured |
| Signer | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| App B uninstall | Not performed |
| Adapter | `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` left in place |
| App A | Reinstalled after the signer change. Previous confirmed signer `452446bf6ebd69f7a7a76d38efc35f004e94af415a911009addd0e59791907ff`. Installed signer `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| App A pin check | `LabTrustConfiguration.matches` normalizes fingerprints by trimming, lowercasing, and removing colon and space characters before compare |

The trust-provisioned App B build was given the payment pipe-format `LAB_TRUSTED_CALLER_SPEC`. That string is the documented payment provisioning form `package|sha256|durableAppId|privCsv|merchants|terminals`.

## Home UI after Connect

Dump: `dist/e2e/ui-after-connect.xml` (package `com.dotroid.ee.integrationlab`).

| UI text | Reading |
| --- | --- |
| `Planes  entry false · payment true · configuration true` | Two of three planes up |
| `SDK  RESOLVED …:0.5.0-e32 … (bundle SHA-256 5916d36d…). · authorization ENTRY_AUTH_REJECTED` | Genuine SDK visible. Entry caller auth rejected |
| `Gate  payment false · processors 1 · QuickMic NOT_AVAILABLE` | Payment gate closed. QuickMic absent |

## Instrumentation

`GenuineSdkBinderProbeTest` on `connectedLabDebugAndroidTest`: 2 tests completed, 0 failed, BUILD SUCCESSFUL.

First probe (pipe-format trust): `dist/e2e/EE_E2E_BINDER_PROBE.log` — entry false / ENTRY_AUTH_REJECTED / 2 of 3 planes.

Latest probe after entry-format `LAB_TRUSTED_CALLER_SPEC=com.dotroid.ee.integrationlab=<sha256>`: `dist/e2e/EE_E2E_BINDER_PROBE_ENTRY_TRUST.log`:

```text
EE_E2E: connect state=CONNECTED entry=true payment=true config=true auth=CERTIFICATE_MATCH detail=SDK present. Planes up: 3 of 3. payment=true configuration=true entry=true.
EE_E2E: getServiceInfo category=PASS code=OK msg=protocol=1001 package=com.dotroid.ee version=0.5.0-e32
EE_E2E: getConfigurationSchema category=PASS code=OK msg=schemaChars=965
EE_E2E: discoverAdapters category=PASS code=OK msg=success=true adapters=0
EE_E2E: submit category=BLOCKED code=PAYMENTS_DISABLED msg=resultCode=REJECTED status=FAILED launchRequired=false error=payments_disabled APP_B_EXTERNAL_LAB_EXECUTION_REQUIRED auth=true
EE_E2E: SETTINGS launched=true msg=SETTINGS launched with engine-issued token. Token value not logged.
EE_E2E: UPDATES launched=true msg=UPDATES launched with engine-issued token. Token value not logged.
```

`discoverAdapters` returned success with **adapters=0** even though `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` is installed. Adapter discovery/trust remains a separate App B remediation item for hardware.

The test also asserts `SdkArtifacts.PRESENT`, SDK status containing `0.5.0-e32`, `certificateTrusted`, and package `com.dotroid.ee`. Those assertions passed with the suite.

## Why the enum says UNAUTHORIZED while two planes are up

`EeIpcClient.connect()` returned `AUTH_REJECTED`. The gateway sets `unauthorizedByService` and `callerAuthorization=ENTRY_AUTH_REJECTED`. `ConnectionDecider` returns `UNAUTHORIZED` whenever `unauthorizedByService` is set, including when payment and configuration are already bound.

Functional classification for this evidence is PARTIALLY_CONNECTED: payment bound, configuration bound, entry not bound. The on-screen and log enum remains UNAUTHORIZED. This report uses both facts and does not relabel the enum.

`discoverAdapters` threw inside App A at `requireEntry()` (`Entry plane is not connected.`) before an entry Binder call. The log category FAIL is that local exception. It is not an adapter response and it is not an App A qualification FAIL. Entry discovery stays BLOCKED.

## Plane table

| Plane | Client | Bound | Authorization evidence |
| --- | --- | --- | --- |
| Payment | `PaymentClient` | yes (`payment=true`) | Bind succeeded. `getServiceInfo` returned protocol `1001`, package `com.dotroid.ee`, version `0.5.0-e32`. Durable caller identity is still the placeholder in finding B-02. Bind is not durable mutual auth |
| Configuration | `ConfigurationClient` | yes (`configuration=true`) | `getConfigurationSchema` returned 965 characters |
| Entry | `EeIpcClient` | no (`entry=false`) | `ENTRY_AUTH_REJECTED`. See finding B-04 |

## Entry rejection and the trust-spec format

On the installed trust-provisioned App B build:

| Plane | Parser / input | Form |
| --- | --- | --- |
| Entry | `HalTrustConfigParser.parsePackageEntries` | `package=sha256[;…]` |
| Payment provisioning | `LAB_TRUSTED_CALLER_SPEC` | `package\|sha256\|durableAppId\|privCsv\|merchants\|terminals` |

The pipe record used for payment provisioning does not satisfy the entry parser. Entry trust parse failure produces `ENTRY_AUTH_REJECTED` while payment and configuration still bind. That split matches the probe.

## Bundle behind the clients

| Check | Result |
| --- | --- |
| Handover ZIP SHA-256 | `5916d36db01f64753262f0dfc70860db21b083f5896b0b011ac3140ce46a989a` MATCH |
| Internal `SHA256SUMS.txt` | OK=166 FAIL=0 |
| SDK | `0.5.0-e32` |
| `SdkArtifacts.PRESENT` | true |
| `:core-model:testDebugUnitTest` | PASS |
| `assembleLabDebug` | BUILD SUCCESSFUL |
| Gateway construction | `PaymentClient` + `ConfigurationClient` + `EeIpcClient` |

## Verdict

| Claim | Verdict |
| --- | --- |
| Typed SDK clients reached App B on device | EVIDENCED for payment and configuration |
| Three planes authenticated and bound | BLOCKED. Entry auth rejected |
| Payment bind equals durable caller auth | no. See report 28 and remediation B-02 |
| Displayed state | UNAUTHORIZED |
| Qualification class | PARTIALLY_CONNECTED evidence |
| Production | NOT_AUTHORIZED |
