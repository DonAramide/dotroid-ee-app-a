# 00 — App B discovery report

**Status:** evidence, not a plan.  
**Date:** 2026-12-17  
**Verdict for this phase:** `APP_A_CONTRACT_BASELINE_ESTABLISHED` with an empty implementation baseline.

## What was inspected

| Location | Result |
| --- | --- |
| `C:\dev\dotroid-emv-engine` | Directory does not exist |
| `C:\dev\dotroid-emv-engine\docs\app-b-aidl\` | Not present |
| Phase 0–7 documents, `MASTER_PROGRAMME_PROGRESS_REGISTER.md` | Not present |
| Checked-in `.aidl` files under `C:\dev`, `E:\iips`, and `E:\DPS test App` | None found |
| `ee-payment-api`, `ee-payment-client`, `ee-ipc-api`, `ee-ipc-client` AARs | None found |
| App B `AndroidManifest.xml` | Not available |

Git metadata for App B (branch, HEAD, working tree, signing certificate, APK version) cannot be reported because the repository is not on this machine.

## Baseline that App A is allowed to use

- Package name expected by the directive: `com.dotroid.ee`
- Protocol name expected by the directive: `DOTROID_PAYMENT_IPC v1.1`
- Bind action families expected by the directive, **not verified against a manifest**:
  - `com.dotroid.ee.action.BIND_EE_SERVICE`
  - `com.dotroid.ee.action.BIND_PAYMENT_SERVICE`
  - `com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE`
- Settings and updates action families, also unverified:
  - `com.dotroid.ee.action.SETTINGS`
  - `com.dotroid.ee.action.UPDATES`

No method in this baseline is classified `IMPLEMENTED_AND_AVAILABLE`. App A does not invent AIDL, Parcelable classes, or a payment engine to fill the gap.

## Discrepancy

The directive describes a public contract. The implementation artifacts that would confirm it are absent. That is recorded as `DOCUMENTED_NOT_IMPLEMENTED` until AIDL and SDK binaries are produced from App B. See `APP_B_INTEGRATION_BLOCKER_REPORT.md`.
