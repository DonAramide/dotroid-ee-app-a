# 24 — Updates, callbacks, and replay (resume)

**Date:** 2026-12-17  
**Device:** HE8558H000567  
**Status:** UPDATES launch evidenced; callbacks and replay NOT_RUN  
**Production:** NOT_AUTHORIZED

Report 09 remains the blocked baseline (`SDK_ARTIFACT_MISSING`, UPDATES action unresolved). This session launched UPDATES through the payment client. No event stream was captured.

## Runtime results

| Operation | Result | Evidence |
| --- | --- | --- |
| UPDATES product UI | PASS for launch | `UPDATES launched=true`. Engine-issued token. Token value not logged |
| `IPaymentCallback.onPaymentEvent` | NOT_RUN | Probe log has no `onPaymentEvent` line. The submit in report 23 ended `REJECTED` / `PAYMENTS_DISABLED` with no events |
| `getTransactionStatus` | NOT_RUN | Not invoked |
| `replayEvents` | NOT_RUN | Not invoked |
| Sequence, gap, and pagination checks | NOT_RUN | No remote sequence was observed |
| Journal reconciliation from the UPDATES surface | NOT_RUN | Launch only |

The gateway registers a callback when `submit` is called. This run produced a synchronous rejection and no logged event. A rejection with zero events is consistent with the gate. It is not a callback qualification.

## What launch evidence covers

`createProductUiLaunchDescriptor("UPDATES")` returned a descriptor and App A started the activity with that token. The token was not written to the log, the UI dump, or this report. Screen contents of App B UPDATES were not inventoried. Caller-scoped journal behaviour on that surface was not observed.

Replay of a launch token was not attempted.

## Verdict

| Claim | Verdict |
| --- | --- |
| UPDATES launch contract | PASS |
| Genuine payment callbacks | NOT_RUN |
| Event replay | NOT_RUN |
| Production | NOT_AUTHORIZED |
