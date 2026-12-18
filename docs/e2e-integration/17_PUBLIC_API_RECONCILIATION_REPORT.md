# 17 — Public API reconciliation (Phase A2)

**Date:** 2026-12-17  
**Phase:** A2  
**Status:** COMPLETE as a source reconciliation against SDK `0.5.0-e32`  
**Runtime coverage:** NOT_RUN  
**Production:** NOT_AUTHORIZED

`PublicContractCatalog` is reconciled to `PUBLIC_API_INVENTORY.json` / SDK `0.5.0-e32` / source tip `2c80699`. Live signatures are prefixed `SDK_0.5.0-e32`. `EXPECTED_UNVERIFIED` is not used on live methods.

This reconciliation is compile-time and unit-tested. No method was invoked on App B. Report 05 remains the blocked runtime baseline. Do not read this report as a Binder PASS.

## Inventory

| Class | Count | Verdict |
| --- | --- | --- |
| AIDL methods in `PublicContractCatalog` | 46 | Reconciled in source |
| QuickMic | 1 record, `NOT_APPLICABLE` | No public contract. App A does not implement PIN cryptography. |
| Runtime `VERIFIED_PASS` | 0 | NOT_RUN |
| Runtime `VERIFIED_FAIL` | 0 | NOT_RUN |
| `CONTRACT_MISMATCH` found in catalog | 0 | Source signatures match the inventory used for this resume |

`:core-model:testDebugUnitTest` PASSED, including `reconciledContractMatchesSdkInventory`, which asserts the 46-key configuration source, QuickMic `NOT_APPLICABLE`, `createProductUiLaunchDescriptor(String surface)`, and `SdkArtifacts.PRESENT`.

## Payment plane — `IPaymentService` (12) plus `IPaymentCallback` (1)

| Method | Privilege in catalog | Availability in catalog |
| --- | --- | --- |
| `getServiceInfo` | NONE | IMPLEMENTED_AND_AVAILABLE |
| `getProtocolVersion` | NONE | IMPLEMENTED_AND_AVAILABLE |
| `getCapabilities` | NONE | IMPLEMENTED_AND_AVAILABLE |
| `negotiateProtocol` | NONE | IMPLEMENTED_AND_AVAILABLE |
| `submitTransaction` | `PAYMENT_SUBMIT` | IMPLEMENTED_BUT_GATED (`PAYMENTS_DISABLED=true`) |
| `getTransactionStatus` | `PAYMENT_STATUS_READ` | IMPLEMENTED_AND_AVAILABLE |
| `cancelTransaction` | `PAYMENT_CANCEL` | IMPLEMENTED_AND_AVAILABLE |
| `registerTransactionListener` | `PAYMENT_EVENT_LISTEN` | IMPLEMENTED_AND_AVAILABLE |
| `unregisterTransactionListener` | NONE | IMPLEMENTED_AND_AVAILABLE |
| `replayEvents` | `PAYMENT_STATUS_READ` | IMPLEMENTED_AND_AVAILABLE |
| `createPaymentLaunchDescriptor` | NONE | IMPLEMENTED_AND_AVAILABLE |
| `createProductUiLaunchDescriptor` | `PRODUCT_UI_LAUNCH` | IMPLEMENTED_AND_AVAILABLE. Surface `SETTINGS` or `UPDATES`. |
| `IPaymentCallback.onPaymentEvent` | CALLBACK | IMPLEMENTED_AND_AVAILABLE |

Protocol expected by App A: `DOTROID_PAYMENT_IPC v1.1`. Encoded protocol in the handover manifest: `1001`. Negotiation on device: NOT_RUN.

## Configuration plane — `IConfigurationService` (5)

| Method | Privilege in catalog | Default App B trust request |
| --- | --- | --- |
| `getConfigurationSchema` | `CONFIG_SCHEMA_READ` | Included |
| `getEffectiveConfiguration` | `CONFIG_READ` | Included |
| `validateConfiguration` | `CONFIG_VALIDATE` | Included |
| `applyConfiguration` | `CONFIG_WRITE` | Not included. Separate owner approval required. |
| `resetConfiguration` | `CONFIG_WRITE` | Not included. Separate owner approval required. |

## Entry plane (28) plus QuickMic

| Interface | Methods | Notes |
| --- | --- | --- |
| `IEEManager` | 15 | `getServiceInfo`, `getProtocolVersion`, `getServiceInstanceId`, `getSupportedIpcCapabilities`, `getHealthService`, `getServiceHealth`, `negotiateProtocol`, `discoverAdapters`, `getAdapterInfo`, `openEntrySession`, `querySession`, `closeEntrySession`, `registerClientCallback`, `unregisterClientCallback`, `resolveUnknownOutcome` |
| `IEntrySession` | 10 | Includes `startDetection`, catalogued `IMPLEMENTED_BUT_GATED` because `CARD_PRESENT_ENABLED=false` |
| `IEntryCallback` | 1 | `onEntryEvent` |
| `IEEHealth` | 1 | `getHealth` |
| `IAdapterInfo` | 1 | `getMetadata` |
| QuickMic | n/a | `capabilityStatus` recorded as `NOT_APPLICABLE` / `FUTURE_INTEGRATION` |

Entry protocol string in the catalog: `DOTROID_EE_ENTRY_IPC v1`. Manifest `protocolEntry` is `1`.

The Phase A5 trust request does not add an entry privilege and does not add `CONFIG_WRITE`. Entry bind authorization is therefore not established by that request.

## Gates that keep methods non-production

| Gate | Effect on the catalog |
| --- | --- |
| `PAYMENTS_DISABLED=true` | `submitTransaction` stays gated |
| `CARD_PRESENT_ENABLED=false` | `startDetection` stays gated |
| `PRODUCTION_QUALIFIED=false` | No production qualification is claimed |

## Verdict

| Claim | Verdict |
| --- | --- |
| Catalog matches SDK 0.5.0-e32 including `createProductUiLaunchDescriptor` | COMPLETE |
| QuickMic | NOT_APPLICABLE |
| Unit assertion of the reconciliation | PASSED |
| Any method executed on the MP45P | NOT_RUN |
| Report 05 runtime coverage | Remains NOT_RUN |
