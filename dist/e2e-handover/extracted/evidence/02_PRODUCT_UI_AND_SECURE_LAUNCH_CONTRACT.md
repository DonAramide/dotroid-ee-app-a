# 02 — Product UI and Secure Launch Contract

**Protocol:** DOTROID_PAYMENT_IPC v1.1 (`PROTOCOL_VERSION=1001`)  
**Package:** `com.dotroid.ee`

## Root cause — installed APK vs SETTINGS/UPDATES

The installed `0.5.0-e32` App B resolved **PAY** but not **SETTINGS** / **UPDATES** because:

| Surface | Historical manifest | External resolve |
|---------|---------------------|------------------|
| HOME | `MAIN`/`LAUNCHER`, `exported=true` | Yes (launcher) |
| PAY | `com.dotroid.ee.action.PAY`, `exported=true` | Yes |
| SETTINGS | **no intent-filter**, `exported=false` | **No** |
| UPDATES | **no intent-filter**, `exported=false` | **No** |

SETTINGS and UPDATES were implemented as **internal** destinations from HOME (explicit class Intents). They were not missing activities — they were intentionally non-exported.

## Remediation (LAB integration — this handover)

Minimum secure external launch contract added (does **not** open admin UI freely):

| Surface | Action | Exported | Gate |
|---------|--------|----------|------|
| HOME | `MAIN`/`LAUNCHER` | true | Launcher |
| PAY | `com.dotroid.ee.action.PAY` | true | Single-use payment launch token from submit / `createPaymentLaunchDescriptor` |
| SETTINGS | `com.dotroid.ee.action.SETTINGS` | true | Single-use product UI token from `createProductUiLaunchDescriptor("SETTINGS")` |
| UPDATES | `com.dotroid.ee.action.UPDATES` | true | Single-use product UI token from `createProductUiLaunchDescriptor("UPDATES")`; journal **caller-scoped** |

Same-app HOME navigation (explicit component, no action) remains allowed without a token for operator console use.

### Kotlin (App A)

```kotlin
val desc = paymentClient.createProductUiLaunchDescriptor("SETTINGS")
require(desc.launchToken.isNotBlank())
startActivity(desc.toProductUiIntent())
```

```kotlin
val desc = paymentClient.createProductUiLaunchDescriptor("UPDATES")
startActivity(desc.toProductUiIntent())
```

```kotlin
// PAY — after ACCEPTED submit or createPaymentLaunchDescriptor(requestId)
startActivity(submit.launchDescriptor!!.toPayIntent())
```

### Security invariants held

- No wildcard trust
- No PAY bypass of acceptance / launch-token validation
- UPDATES external view is **not** full admin history
- SETTINGS never shows keys, PAN, PIN, or processor credentials
- Token: SHA-256 stored, single-use, 60s TTL

## Integration Console

Embedded inside SETTINGS (non-secret bind actions, protocol version, gates). Not a separate exported activity.
