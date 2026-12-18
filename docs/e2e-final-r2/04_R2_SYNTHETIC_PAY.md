# 04 — R2 Synthetic PAY (NGN 500000 PURCHASE)

Date: 2026-12-18
Tests: `t03_syntheticPurchaseLifecycle`, PAY part of `t04_payLaunchAndTokenReplay`
Execution: App B LAB synthetic window, `MOCK_PROCESSOR`, results prefixed `[LAB]`.
Scope: merchant `M1`, terminal `T1`, amount `500000` minor units, currency NGN.

## Lifecycle

| Step | Result | Value |
|------|--------|-------|
| `submitTransaction` | PASS | `resultCode=ACCEPTED launchRequired=true` |
| Await terminal status | PASS | `status=APPROVED` |
| Same request again | PASS | `resultCode=DUPLICATE status=APPROVED` |
| Same requestId, changed amount | PASS | `resultCode=CONFLICT error=idempotency_conflict` |
| Events delivered to the submit callback | **App B defect** | `events=0`; see RR-09 |
| Cancel after APPROVED | **App B defect** | `cancel success=true`, the approved transaction is relabelled CANCELLED without a reversal; see RR-08 |

## PAY activity

| Step | Result |
|------|--------|
| App-wide listener (`registerListener(id, null)`) | `[1:TRANSACTION_ACCEPTED, 2:TRANSACTION_PROCESSING, 3:TRANSACTION_COMPLETED:APPROVED]`, identical to replay |
| First launch with a one-shot token | Shown: `PAY`, `Approved`, `500000 NGN`, `[LAB] Approved (synthetic)`, `PURCHASE` |
| Relaunch with the same token | Denied |
| Launch with a forged token | Denied ("Launch requires a one-shot payment token from App B.") |

## Not qualifiable

The decline path is not reachable: the LAB `MockPaymentProcessor` always approves. See RR-05.

Result: **PASS with App B defects recorded** (RR-08, RR-09); decline path NOT_RUN (RR-05).

Evidence: `evidence/R2_t03_syntheticPurchaseLifecycle.log`, `evidence/R2_t04_payLaunchAndTokenReplay.log`, `evidence/regression/`
