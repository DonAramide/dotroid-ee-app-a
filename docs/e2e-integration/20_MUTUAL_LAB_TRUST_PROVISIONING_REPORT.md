# 20 — Mutual LAB trust provisioning (Phase A5)

**Date:** 2026-12-17  
**Phase:** A5  
**Status:** EVIDENCE_RECORDED — one side pinned, the other side requested  
**Mutual trust:** NOT_ESTABLISHED  
**Runtime Binder:** NOT_RUN / BLOCKED  
**Production:** NOT_AUTHORIZED

Report 03 recorded the blocked baseline: App A had an empty pin list, and App B's caller policy was not modified. This resume pins the measured App B signer in App A and writes the App B provisioning request. It does not apply that request, and it does not authorize `com.dotroid.ee.integrationlab.untrusted`.

## Signers measured for this resume

| Application | SHA-256 | Role in this phase |
| --- | --- | --- |
| App B handover and pre-update install | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` | Pinned in App A `lab_trust.json` |
| App A lab APK built this resume | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` | Caller fingerprint in the App B request |
| App A last confirmed on-device build (report 03) | `452446bf6ebd69f7a7a76d38efc35f004e94af415a911009addd0e59791907ff` | Not the signer of the new APK. Install of the new APK is NOT_CONFIRMED. |
| Adapter `0.4.0-phase3c3` | `7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d` | Not a caller. Not replaced. |

App A and App B use the same Android Debug certificate on this machine. The pin matches that digest. A shared debug certificate is not a production trust anchor and is not a substitute for App B's caller allow-list.

## App A side — pin written, not yet proven on device

`app/src/main/assets/lab_trust.json` now contains one approved digest:

| Field | Value |
| --- | --- |
| `approvedCertificateSha256` | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| `source` | App B handover `RELEASE_MANIFEST` / `trust/APP_B_SIGNER_SHA256.txt` |
| `handoverCommit` | `2c80699` |

The file states that mutual caller trust still requires App B `LAB_TRUSTED_CALLER_SPEC` provisioning. The pin is in the working tree. The lab APK that embeds it has SHA-256 `28c1fbabe1bc7e82727edad1e0cf1190818fd6b91ae1a1a5060041c018d077d6`. That APK is not confirmed installed, because the device went offline during the install attempt.

## App B side — request only

The exact Gradle property is in `APP_B_LAB_TRUST_PROVISIONING_REQUEST.md`. It has not been applied. App B on the device is still the pre-update package until an in-place update is confirmed. Even after an update, the packaged handover APK does not contain this caller spec unless App B is rebuilt with the property.

Default privileges requested:

`PAYMENT_SUBMIT`, `PAYMENT_STATUS_READ`, `PAYMENT_CANCEL`, `PAYMENT_EVENT_LISTEN`, `CONFIG_SCHEMA_READ`, `CONFIG_READ`, `CONFIG_VALIDATE`, `PRODUCT_UI_LAUNCH`

| Privilege | In the default request |
| --- | --- |
| Payment submit, status, cancel, events | yes |
| Configuration schema, read, validate | yes |
| `PRODUCT_UI_LAUNCH` | yes |
| `CONFIG_WRITE` | no — optional and only after a separate owner approval |
| Untrusted package `com.dotroid.ee.integrationlab.untrusted` | never |

Merchant allow-list in the request: `M1`, `merch-test-1`. Terminal allow-list: `T1`, `TID-TEST-001`. Durable id: `appA:integrationlab`. Package: `com.dotroid.ee.integrationlab`.

`submitTransaction` remains gated by `PAYMENTS_DISABLED=true` even if `PAYMENT_SUBMIT` is later granted. `PRODUCTION_QUALIFIED` stays `false`. `CARD_PRESENT_ENABLED` stays `false`.

## What blocks a Binder session

1. Device HE8558H000567 went offline. Reconnect and confirm which APK bytes are installed.
2. App B must be rebuilt with the caller property (or an equivalent signed trust entry) and installed in place. The current handover APK does not include this caller.
3. App A lab APK `28c1fbab…` must be the installed `com.dotroid.ee.integrationlab` build so the pin file and the signer match this request.
4. Until those three are true, `LabIntegrationGateway.connect` is NOT_RUN. A compile of `PaymentClient` is not a connected plane.

## Verdict

| Claim | Verdict |
| --- | --- |
| App A pin matches handover App B signer | RECORDED in source |
| App B caller trust applied | NOT_APPLIED |
| Untrusted package authorized | no |
| `CONFIG_WRITE` granted | no |
| Mutual LAB trust | NOT_ESTABLISHED |
| Three-plane Binder | NOT_RUN / BLOCKED |
