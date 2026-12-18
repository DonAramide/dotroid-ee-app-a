# 26 — SAFE_ONLY and idempotency (resume)

**Date:** 2026-12-17  
**Device:** HE8558H000567  
**Status:** BLOCKED for processor outcomes and for duplicate execution  
**Production:** NOT_AUTHORIZED

Report 10 remains the NOT_RUN baseline for scenarios A–G. One typed submit ran this session. It was rejected by `PAYMENTS_DISABLED` before acceptance. That rejection is the negative control in report 23. It does not execute scenarios A–G.

## Scenarios

| Scenario | Resume result | Why |
| --- | --- | --- |
| A Synthetic approval | BLOCKED | No `ACCEPTED` result and no events. Gate still rejects external submit |
| B Synthetic decline | BLOCKED | No processor decline was returned. `REJECTED` / `payments_disabled` is the gate, not a scheme or processor decline |
| C Local failure and limited fallback | NOT_RUN | No fallback path was driven after an acceptance |
| D Unknown outcome blocks a second submission | BLOCKED | No unknown outcome exists to enforce. Durable journal not evidenced (finding B-03) |
| E Duplicate request does not duplicate execution | BLOCKED | A duplicate pair was not submitted. In-memory journal is not idempotency evidence across process death |
| F Conflicting duplicate | NOT_RUN | No second fingerprint was sent |
| G Concurrent hardware ownership | BLOCKED | Entry plane is down. No session was opened |

The submit draft used `routingPolicy=SAFE_ONLY`. Routing policy on a request that the gate rejects does not show that `SafeOnlyProcessorRouter` ran.

No NIBSS, Interswitch, Kimono, or RexConnect call was made. No production credential was loaded. `PRODUCTION_QUALIFIED` was not switched on.

## Verdict

| Claim | Verdict |
| --- | --- |
| SAFE_ONLY approval or decline on a synthetic processor | BLOCKED |
| Idempotent duplicate suppression | BLOCKED |
| Gate negative control | EVIDENCED in report 23, separate from these scenarios |
| Production | NOT_AUTHORIZED |
