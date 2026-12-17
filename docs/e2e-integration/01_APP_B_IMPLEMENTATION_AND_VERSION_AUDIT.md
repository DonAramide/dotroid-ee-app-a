# 01 — App B implementation and version audit

**Installed package:** `com.dotroid.ee` `0.5.0-e32` (versionCode 1)  
**Source commit:** unavailable  
**Selected classification:** `PROVENANCE_UNVERIFIED`

## What was inspected

The installed APK manifest was read through `dumpsys package` and `apksigner verify --print-certs` on the pulled base APK. The APK was not decompiled to reconstruct AIDL. No service implementation, Parcelable, journal, idempotency rule, or production gate was opened, because the authoritative source tree is not on this machine.

## Manifest evidence

Present in `0.5.0-e32`:

- Entry host: `com.dotroid.ee/.app.EeHostService` with `com.dotroid.ee.action.BIND_EE_SERVICE`
- Payment host: `com.dotroid.ee/.app.payment.PaymentHostService` with `com.dotroid.ee.action.BIND_PAYMENT_SERVICE`
- Configuration host: `com.dotroid.ee/.app.config.ConfigurationHostService` with `com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE`
- Home: `com.dotroid.ee/.app.ui.HomeActivity`
- Pay: `com.dotroid.ee/.app.ui.PayActivity` with `com.dotroid.ee.action.PAY`

Absent from the resolver tables:

- `com.dotroid.ee.action.SETTINGS`
- `com.dotroid.ee.action.UPDATES`

A vendor adapter is installed separately as `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3`. Its presence shows a Topwise bind service and CLOUDPOS permissions. It does not prove that the payment orchestrator, journal, SAFE_ONLY routing, or production gates inside App B match any particular source commit.

## Required implementation checklist

| Area | Result |
| --- | --- |
| EeHostService component name | Declared |
| IEEManager, IEntrySession, entry callbacks, capability discovery, entry lifecycle | Not inspectable. No AIDL in the App A workspace. |
| PaymentHostService component name | Declared |
| IPaymentService, IPaymentCallback, request and result Parcelables, launch descriptor, replay, orchestration, journal | Not inspectable |
| ConfigurationHostService component name | Declared |
| Schema, effective configuration, validate, apply, reset | Not inspectable |
| HOME and PAY activities | Declared |
| SETTINGS and UPDATES activities | Launch actions do not resolve |
| Caller certificate authentication, privileges, protocol negotiation, single-use launch, hardware arbitration, SAFE_ONLY | Not inspectable |

## Why the other classifications were not selected

- `CURRENT_AND_COMPATIBLE` requires a source commit and a matching SDK. Neither is present.
- `OLDER_ENTRY_ONLY_BUILD` does not fit. Payment and configuration services are declared.
- `PAYMENT_IMPLEMENTATION_MISSING` is not proven. A payment service and a PAY activity are declared. Their behavior is unverified.
- `CONTRACT_INCOMPATIBLE` is not proven. There is no authoritative AIDL to diff against the directive inventory.

`PROVENANCE_UNVERIFIED` is the classification. The installed build must not be treated as the completed payment-engine programme.

## Effect on later phases

No newer App B build was found locally, so none was installed. The existing installation was not replaced and its data was not cleared. Integration phases that need source, AIDL, or public AARs stay blocked.
