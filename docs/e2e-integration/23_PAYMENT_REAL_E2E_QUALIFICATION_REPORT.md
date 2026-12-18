# 23 — Payment qualification (resume)

**Date:** 2026-12-17  
**Device:** HE8558H000567  
**Purchase success:** BLOCKED  
**Negative control:** EVIDENCED  
**Production:** NOT_AUTHORIZED

Report 07 remains the historical `NOT_SUBMITTED` / `SDK_ARTIFACT_MISSING` baseline. This session did reach `submitTransaction`. The engine rejected it. No purchase is recorded as accepted.

## Submit that ran

Probe draft: PURCHASE, amount minor `500000`, currency `NGN`, merchant `M1`, terminal `T1`, routing `SAFE_ONLY`, client reference `app-a-e2e`. The request id was a fresh `e2e-<uuid>` and is not required to replay this finding.

Logged result:

```text
EE_E2E: submit category=BLOCKED code=PAYMENTS_DISABLED msg=resultCode=REJECTED status=FAILED launchRequired=false error=payments_disabled APP_B_EXTERNAL_LAB_EXECUTION_REQUIRED auth=true
```

| Field | Observed |
| --- | --- |
| `resultCode` | `REJECTED` |
| `status` | `FAILED` |
| `launchRequired` | false |
| Error | `payments_disabled` |
| App A category | `BLOCKED` |
| Authoritative | true |
| Payment events in the probe log | none |
| `ACCEPTED` | absent |

`authoritative=true` means the typed client returned this rejection. It does not mean a payment was accepted.

## Classification

`PAYMENTS_DISABLED` remains true (finding B-01). Home showed `Gate  payment false`. Rejecting this submit is a successful negative control. It is BLOCKED for purchase success. It is not an App A FAIL.

Acceptance of a synthetic purchase requires `resultCode=ACCEPTED` and payment events for that request. Those facts are absent. Report 26 does not treat this rejection as SAFE_ONLY approval, decline, or unknown-outcome handling.

## What else was not run

| Step | Result |
| --- | --- |
| Payment plane bind | PASS (`payment=true`) |
| `getServiceInfo` | PASS, protocol `1001`, version `0.5.0-e32` |
| Durable caller identity | BLOCKED. Bind does not establish it. Finding B-02 |
| `createPaymentLaunchDescriptor` / PAY activity | NOT_RUN |
| Launch-descriptor replay | NOT_RUN |
| `cancelTransaction` | NOT_RUN |
| `getTransactionStatus` after an acceptance | NOT_RUN |
| Live processor (NIBSS, Interswitch, Kimono, RexConnect) | not attempted |

`launchRequired=false` matches a gate rejection before a PAY handoff. The approved PAY launch contract was not exercised.

## Verdict

| Claim | Verdict |
| --- | --- |
| Typed submit reached App B | EVIDENCED |
| Gate rejects external submit while `PAYMENTS_DISABLED=true` | EVIDENCED negative control |
| Synthetic purchase accepted | BLOCKED |
| App A defect for this rejection | none recorded |
| Production | NOT_AUTHORIZED |
