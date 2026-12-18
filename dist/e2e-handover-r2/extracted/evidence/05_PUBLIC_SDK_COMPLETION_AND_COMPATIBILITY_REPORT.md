# 05 — Public SDK Completion and Compatibility Report

## Changes

| Item | Result |
|------|--------|
| `ConfigurationClient.resetConfiguration(scope, reason, expectedConfigurationVersion)` | IMPLEMENTED — wraps genuine AIDL |
| Unauthorized reset without `CONFIG_WRITE` | Host returns UNAUTHORIZED (App A LAB trust does not grant CONFIG_WRITE) |
| `PaymentTransactionResult` | NOT invented — keep `PaymentStatusSnapshot` + `PaymentEvent` |
| Protocol | Remains **DOTROID_PAYMENT_IPC v1.1 / 1001** (additive methods only; wire compatible for prior clients that ignore new Stub txn codes carefully — App A must rebuild against 0.5.1 clients) |
| App / SDK version | **0.5.1-e32-lab** (versionCode 2) |
| Prior Maven `0.5.0-e32` | Not overwritten — r2 artifacts use `0.5.1-e32-lab` |

## Public invocation paths

| Plane | Client | Notes |
|-------|--------|-------|
| Entry | `EeIpcClient` + `AndroidEeServiceConnector` | Protocol v1 |
| Payment | `PaymentClient` | includes `createProductUiLaunchDescriptor` |
| Configuration | `ConfigurationClient` | schema/effective/validate/apply/**reset** |

## Consumer compile

Independent Kotlin consumer must depend on `0.5.1-e32-lab` artifacts from `dist/e2e-handover-r2/maven/`.
