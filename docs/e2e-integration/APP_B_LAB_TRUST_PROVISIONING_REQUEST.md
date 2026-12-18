# App B LAB trust provisioning request

**Date:** 2026-12-17  
**Status:** DUAL-FORMAT CONFLICT — pipe form and equals form were each applied on-device for evidence; unified schema still required from App B  

**Audience:** owner of App B `com.dotroid.ee` on `feat/ee-payment-engine`  
**Do not authorize** `com.dotroid.ee.integrationlab.untrusted`.  
**Do not grant** `CONFIG_WRITE` with this request.

## Exact property

Pass this on the App B debug/LAB build that will be installed in place on HE8558H000567. The fingerprint is the `apksigner` SHA-256 of `app/build/outputs/apk/lab/debug/app-lab-debug.apk` (`28c1fbabe1bc7e82727edad1e0cf1190818fd6b91ae1a1a5060041c018d077d6`).

```text
-Pdotroid.lab.caller.trust=com.dotroid.ee.integrationlab|da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c|appA:integrationlab|PAYMENT_SUBMIT,PAYMENT_STATUS_READ,PAYMENT_CANCEL,PAYMENT_EVENT_LISTEN,CONFIG_SCHEMA_READ,CONFIG_READ,CONFIG_VALIDATE,PRODUCT_UI_LAUNCH|M1,merch-test-1|T1,TID-TEST-001
```

### Entry-plane format (required for EeHostService / HalTrustConfigParser)

```text
-Pdotroid.lab.caller.trust=com.dotroid.ee.integrationlab=da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c
```

**Conflict:** a single `LAB_TRUSTED_CALLER_SPEC` cannot currently satisfy both parsers. Pipe form enables documented payment entitlements text but causes entry `ENTRY_AUTH_REJECTED`. Equals form connects all three planes on device (`CONNECTED` 3/3) but does not carry privilege/merchant/terminal CSV. App B must unify these into one authoritative LAB trust schema and wire `PaymentHostService.resolveCaller()` to it (today it still uses `payapp:uid-*`).

## Fields

| Field | Value |
| --- | --- |
| Package | `com.dotroid.ee.integrationlab` |
| Signer SHA-256 | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| Durable application id | `appA:integrationlab` |
| Privileges | `PAYMENT_SUBMIT`, `PAYMENT_STATUS_READ`, `PAYMENT_CANCEL`, `PAYMENT_EVENT_LISTEN`, `CONFIG_SCHEMA_READ`, `CONFIG_READ`, `CONFIG_VALIDATE`, `PRODUCT_UI_LAUNCH` |
| Merchants | `M1`, `merch-test-1` |
| Terminals | `T1`, `TID-TEST-001` |

The signer digest is also the App B Android Debug signer on this machine (`trust/APP_B_SIGNER_SHA256.txt`). Trust is still package plus digest plus privilege. Do not treat the shared debug key as a wildcard.

## Not included

| Item | Rule |
| --- | --- |
| `CONFIG_WRITE` | Omitted. `applyConfiguration` and `resetConfiguration` stay unauthorized. A later grant needs a separate owner approval and a new build. This file does not contain that grant. |
| `com.dotroid.ee.integrationlab.untrusted` | Never add this package to a LAB override or a signed allow-list. |
| Partner package | Not in this request. |
| Production gates | Leave `PAYMENTS_DISABLED=true`, `PRODUCTION_QUALIFIED=false`, `CARD_PRESENT_ENABLED=false`. |

## Install constraints

| Item | Value |
| --- | --- |
| Device | Topwise MP45P HE8558H000567, Android 8.1.0 / API 27 |
| Pre-update App B file SHA-256 | `1a2eafc1948af09dfcc37d916b2a242237574f0b6be19ef033fcf8bb3d4e13c2` |
| Pre-update signer | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` (MATCH) |
| In-place update | SAFE for a build signed with that same debug certificate |
| Adapter `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` | Do not replace |
| Current device | Online. App A lab APK installed (signer `da2fed50…`). |

Equals-format trust rebuild produced `CONNECTED` 3/3 on HE8558H000567 (`dist/e2e/EE_E2E_BINDER_PROBE_ENTRY_TRUST.log`). Pipe-format trust produced payment+config only. Handover APK digest `7443cdad…` remains the packaged artifact from tip `2c80699`; trust rebuilds differ. Do not call a trust rebuild the unmodified handover APK.
