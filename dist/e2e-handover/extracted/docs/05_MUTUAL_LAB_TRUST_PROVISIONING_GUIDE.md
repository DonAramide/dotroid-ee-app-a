# 05 — Mutual LAB Trust Provisioning Guide

**Do not distribute private keys. Do not authorize the untrusted application. Do not use wildcard trust.**

## App A identities under test

| Role | Package | Authorize? |
|------|---------|------------|
| Integration Lab App A | `com.dotroid.ee.integrationlab` | Yes (LAB) after cert pin |
| Partner | `com.dotroid.ee.integrationlab.partner` | Optional partner role only |
| Untrusted | `com.dotroid.ee.integrationlab.untrusted` | **Never** |

## How App B authenticates callers

1. Explicit bind actions (`BIND_EE_SERVICE` / `BIND_PAYMENT_SERVICE` / `BIND_CONFIGURATION_SERVICE`).
2. Runtime `CallerAuthenticator`: `Binder.getCallingUid()` → unique package → SHA-256 signing cert digest.
3. Match against LAB trust override (`LAB_TRUSTED_CALLER_SPEC`) **or** signed trust topology (`SIGNED_TRUST_CONFIG_B64` + anchor pubkey).
4. Privilege / merchant / terminal entitlements from the matched trust entry.
5. Payment launch tokens additionally bind audience to `durableAppId`.

Debug certificates observed on device are **not** automatic trust anchors.

## LAB provisioning (preferred for this handover)

Build App B debug/LAB with Gradle property:

```text
-Pdotroid.lab.caller.trust=<package>|<sha256hex>|<durableAppId>|<privCsv>|<merchants>|<terminals>
```

Example (replace fingerprint after measuring App A APK):

```text
-Pdotroid.lab.caller.trust=com.dotroid.ee.integrationlab|REPLACE_WITH_APP_A_CERT_SHA256|appA:integrationlab|PAYMENT_SUBMIT,PAYMENT_STATUS_READ,PAYMENT_CANCEL,PAYMENT_EVENT_LISTEN,CONFIG_SCHEMA_READ,CONFIG_READ,CONFIG_VALIDATE,PRODUCT_UI_LAUNCH|M1,merch-test-1|T1,TID-TEST-001
```

Measure App A cert:

```text
apksigner verify --print-certs path\to\app-a.apk
# or
keytool -printcert -jarfile path\to\app-a.apk
```

Normalize SHA-256 to lowercase hex without colons.

### Required fields

| Field | Meaning |
|-------|---------|
| Approved package | Exact package name |
| Approved signer fingerprint | SHA-256 of signing cert |
| Durable application identity | Stable `durableAppId` string used in journal / launch audience |
| Privileges | Subset of `PaymentContract` PRIV_* constants |
| Merchant / terminal entitlement | Allow-lists checked on submit |
| Policy expiry / revocation | Signed trust envelopes support revocation lists; LAB override is build-time and must be rebuilt to revoke |

### Configuration-write

Grant `CONFIG_WRITE` only when App A must mutate admin defaults. Prefer read/validate-only for integration lab.

## Signed trust ceremony (production-shaped LAB)

See `docs/app-b-aidl/phase8a/PHASE8A_SIGNED_TRUST_CEREMONY_PLAN.md`. Public envelopes only in BuildConfig; private ceremony keys never ship in the handover bundle.

## App B LAB signing fingerprints (verifiable)

From Phase 8A signing report (re-verify against built APK):

| Artifact | Cert SHA-256 | Class |
|----------|--------------|-------|
| ee-app-debug.apk | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` | Android Debug |
| ee-app-release LAB GateB1 | `dec5294668a02a65a310f149ffc2d4918879a481672ed6d4bacf5af1d63bc758` | LAB release |
| Topwise adapter (debug/test) | `7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d` | LAB adapter |

Handover also ships `trust/APP_B_SIGNER_SHA256.txt` computed from the packaged APK.

## Installation conflict warning

If the device App B was signed with a **different** cert than the handover APK, Android will refuse an in-place update (`SIGNER_CONFLICT`). Do **not** uninstall without owner authorization. Report and wait for decision.

## Untrusted package

`com.dotroid.ee.integrationlab.untrusted` must remain absent from all trust specs and signed allow-lists.
