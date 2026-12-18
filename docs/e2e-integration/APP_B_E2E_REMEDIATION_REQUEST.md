# App B E2E remediation request

**Date:** 2026-12-17  
**Status:** REQUEST_ONLY — App B was not patched from this workspace  
**Audience:** owner of App B `com.dotroid.ee` on `feat/ee-payment-engine`  
**Device evidence:** HE8558H000567, trust-provisioned debug rebuild, signer `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c`  
**Programme verdict this session:** `APP_A_APP_B_E2E_LAB_QUALIFICATION_PARTIAL_PASS`  
**Production:** NOT_AUTHORIZED

Reports 00–20 stay in force for their own timestamps. `APP_B_LAB_TRUST_PROVISIONING_REQUEST.md` is still the caller-spec request. This file is the defect list those builds must clear before the blocked rows in report 29 can move.

Do not authorize `com.dotroid.ee.integrationlab.untrusted`. Do not treat a shared Android Debug certificate as a wildcard. Leave `PRODUCTION_QUALIFIED=false` and `CARD_PRESENT_ENABLED=false` unless a later owner instruction opens a specific non-financial window. Do not replace adapter `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3`.

## Session facts the fixes must explain

Probe logs:

1. Pipe-format trust → `dist/e2e/EE_E2E_BINDER_PROBE.log` — entry AUTH_REJECTED, payment+config up.
2. Entry-format trust `package=sha256` → `dist/e2e/EE_E2E_BINDER_PROBE_ENTRY_TRUST.log`:

```text
connect state=CONNECTED entry=true payment=true config=true auth=CERTIFICATE_MATCH
getServiceInfo category=PASS protocol=1001 package=com.dotroid.ee version=0.5.0-e32
getConfigurationSchema category=PASS schemaChars=965
discoverAdapters category=PASS success=true adapters=0
submit category=BLOCKED PAYMENTS_DISABLED resultCode=REJECTED status=FAILED launchRequired=false error=payments_disabled
SETTINGS launched=true
UPDATES launched=true
```

Three planes can connect when entry uses `HalTrustConfigParser` format. Documented payment pipe-format still breaks entry parse. `discoverAdapters` returns zero adapters despite installed Topwise `0.4.0-phase3c3`. Submit remains an authoritative gate rejection with no `ACCEPTED` and no events. Payment `resolveCaller()` still uses `payapp:uid-*` regardless of trust format.

## B-01 — External lab payment still gated

`PAYMENTS_DISABLED` is still true. Home showed `Gate  payment false`. The external submit returned `resultCode=REJECTED`, `status=FAILED`, `launchRequired=false`, error `payments_disabled`.

Purchase success requires `ACCEPTED` plus payment events. This rejection is a valid negative control and is BLOCKED for purchase success. It is not an App A failure.

**Acceptance test**

1. With the gate left on, repeat an external submit from `com.dotroid.ee.integrationlab` and record `REJECTED` / `PAYMENTS_DISABLED` / `launchRequired=false` and an empty event list. That is the negative control.
2. A purchase-success run is a separate owner-approved lab window. It must return `resultCode=ACCEPTED` for a known request id and at least one `onPaymentEvent` for that id, on a synthetic processor that cannot reach a live acquirer.
3. Absence of step 2 keeps E2E-014, E2E-023, and E2E-024 BLOCKED.

## B-02 — Payment caller identity ignores `LAB_TRUSTED_CALLER_SPEC`

`PaymentHostService.resolveCaller()` still hardcodes:

| Field | Placeholder still in effect |
| --- | --- |
| `durableAppId` | `payapp:uid-$uid` |
| `signerSha256` | `lab-unsigned` |
| Privileges | a fixed set, not the spec |

The method does not consume `LAB_TRUSTED_CALLER_SPEC`. The spec requested for this lab is:

```text
com.dotroid.ee.integrationlab|da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c|appA:integrationlab|PAYMENT_SUBMIT,PAYMENT_STATUS_READ,PAYMENT_CANCEL,PAYMENT_EVENT_LISTEN,CONFIG_SCHEMA_READ,CONFIG_READ,CONFIG_VALIDATE,PRODUCT_UI_LAUNCH|M1,merch-test-1|T1,TID-TEST-001
```

A successful `payment.connect()` does not establish mutual durable payment authentication.

**Acceptance test**

1. Bind the payment plane from `com.dotroid.ee.integrationlab` signed by `da2fed50…`.
2. The resolved caller recorded by App B shows `durableAppId=appA:integrationlab`, signer SHA-256 equal to the measured App A certificate (lowercase hex, no colons), and the privilege list from the spec.
3. Merchant and terminal checks use `M1` / `merch-test-1` and `T1` / `TID-TEST-001`.
4. A log line that only says the payment service bound is not acceptance.
5. `CONFIG_WRITE` stays absent unless a later request adds it.

## B-03 — Payment journal still in memory

Prior App B closure reported an in-memory journal. This session collected no persistence evidence. Handover text that names `PaymentJournal` does not replace a device test. Durable recovery and cross-death idempotency stay BLOCKED.

**Acceptance test**

1. Under an owner-approved synthetic window, accept one request and record its id, status, and event sequence.
2. Kill the App B process. Do not clear application data.
3. After restart, `getTransactionStatus` for that id returns the same status.
4. A duplicate submit of that id does not create a second execution.
5. Until steps 2–4 are logged, E2E-025, E2E-026, and E2E-027 stay BLOCKED.

## B-04 — Entry trust spec format conflicts with the payment spec

| Consumer | Expected form |
| --- | --- |
| `HalTrustConfigParser.parsePackageEntries` | `package=sha256[;…]` |
| Documented payment `LAB_TRUSTED_CALLER_SPEC` | `package\|sha256\|durableAppId\|privCsv\|merchants\|terminals` |

The pipe record used for the trust-provisioned build fails entry parsing. Observed result: `ENTRY_AUTH_REJECTED`, `entry=false`, while `payment=true` and `configuration=true`. `discoverAdapters` then fails inside App A because the entry client is absent. That local exception is a consequence of B-04, not an adapter failure.

**Acceptance test**

1. One lab build accepts the same caller for entry and payment. Either the entry parser accepts the pipe spec, or a second documented entry property in `package=sha256` form is applied and its value is recorded next to the pipe spec.
2. Connect shows `entry=true` and does not set `ENTRY_AUTH_REJECTED`.
3. `discoverAdapters` returns a Binder result that includes `com.dotroid.ee.adapter.topwise` at `0.4.0-phase3c3`.
4. Card detection stays out of scope until that discovery result exists. `CARD_PRESENT_ENABLED` stays false until a separate non-financial instruction.

## B-05 — `resetConfiguration` client wrapper gap

`IConfigurationService.resetConfiguration` exists in the AIDL. `ConfigurationClient` 0.5.0-e32 does not expose it. App A records `CLIENT_WRAPPER_GAP` and does not call the method. This is an SDK wrapper gap, not a device reset result.

**Acceptance test**

1. A published client at the integrated version exposes `resetConfiguration` with the AIDL signature, or a documented replacement wrapper is versioned in the public SDK.
2. App A can invoke it and receive a typed result.
3. A successful reset still requires an explicit `CONFIG_WRITE` grant. This request does not add that grant.

## Suggested rebuild order

1. Fix B-02 and B-04 in one trust-provisioned debug build signed with `da2fed50…`.
2. Install in place on HE8558H000567. Do not uninstall App B. Do not replace the adapter.
3. Record the new App B APK SHA-256. The handover file `7443cdad…` is the pre-trust-spec APK and will not match this rebuild.
4. Re-run `GenuineSdkBinderProbeTest` and attach a sanitized log.
5. Leave B-01 and B-03 closed only when their acceptance tests are in that log. Opening the payment gate is a separate owner decision.

## Out of scope for this request

| Item | Rule |
| --- | --- |
| Production qualification | Remains NOT_AUTHORIZED |
| Live acquirer transactions | Not requested |
| QuickMic | NOT_APPLICABLE |
| Untrusted package | Never add it |
| App B data wipe | Not requested |
