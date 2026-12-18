# 05 — R2 UPDATES and Event Replay

Date: 2026-12-18
Tests: replay part of `t03_syntheticPurchaseLifecycle`, UPDATES part of `t04_payLaunchAndTokenReplay`

| Check | Result | Value |
|-------|--------|-------|
| `replayEvents` from sequence 0 | PASS | `events=3 hasMore=false next=3` |
| `replayEvents` past the end | PASS | `events=0` |
| Replay equals live listener delivery | PASS | ACCEPTED, PROCESSING, COMPLETED:APPROVED |
| UPDATES activity launch | PASS | `denied=false lines=3 mentionsPayRequest=true` (caller-scoped) |
| Replay after `:ee` process death | PASS | 3 events; see `09_R2_PROCESS_DEATH_RECOVERY.md` |

Observation: a listener filtered by requestId cannot be registered before the caller owns the
request (`NOT_FOUND 2006`). App A uses an app-wide listener and filters by requestId itself.
Recorded with RR-09.

Result: **PASS**.
