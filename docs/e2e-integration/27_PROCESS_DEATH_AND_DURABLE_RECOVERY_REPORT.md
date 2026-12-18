# 27 — Process death and durable recovery (resume)

**Date:** 2026-12-17  
**Device:** HE8558H000567  
**Status:** BLOCKED  
**Production:** NOT_AUTHORIZED

Report 11 remains the NOT_RUN baseline. This resume adds a positive blocker: the payment journal is still the in-memory journal from the prior App B closure (finding B-03). Recovery and idempotency across process death stay BLOCKED until persistence is shown on device. A handover document that names `PaymentJournal` is not that evidence.

## What was not executed

No process-death case was run:

| Case | Result |
| --- | --- |
| App A death during an accepted payment | BLOCKED. No payment was accepted |
| App B death during an accepted payment | BLOCKED. No payment was accepted. Journal persistence not evidenced |
| Binder or callback death after `ACCEPTED` | BLOCKED |
| Activity recreation, PAY closure, backgrounding | NOT_RUN |
| Client timeout versus authoritative status | NOT_RUN |
| Expired, replayed, or unauthorized launch descriptor | NOT_RUN |
| Configuration change during an accepted transaction | NOT_RUN |

The only financial-shaped call was the gated submit in report 23 (`REJECTED`, `launchRequired=false`, no events). Killing either process after that rejection would not create a recoverable payment. It was not done. App B data was not cleared. `com.iips.dotroid` was not force-stopped.

## Acceptance condition that is still open

A future lab run qualifies recovery only when all of the following are true:

1. A non-production synthetic submit returns `ACCEPTED` with events, under an owner-approved gate window.
2. App B is process-killed after that acceptance.
3. After restart, `getTransactionStatus` for the same request id returns the pre-death status.
4. A duplicate submit of the same request does not create a second execution.

Until those observations exist, durable recovery remains BLOCKED. An in-memory map fails that condition by construction.

## Verdict

| Claim | Verdict |
| --- | --- |
| Process-death suite executed | no |
| Durable journal evidenced | no |
| Recovery qualification | BLOCKED |
| Production | NOT_AUTHORIZED |
