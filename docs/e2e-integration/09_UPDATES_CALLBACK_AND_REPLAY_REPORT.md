# 09 — Updates, callback, and replay report

**Status:** NOT_RUN against App B

App A's Updates screen shows local references only. After the blocked purchase it showed one local reference and zero redacted events. Status and replay from that screen called the blocked gateway:

| Call | Result category | Error | Connection |
| --- | --- | --- | --- |
| `IPaymentService.getTransactionStatus` | BLOCKED | SDK_ARTIFACT_MISSING | UNAUTHORIZED |
| `IPaymentService.replayEvents` | BLOCKED | SDK_ARTIFACT_MISSING | UNAUTHORIZED |

Those rows are client diagnostics. App B did not deliver a callback, and App A did not register a remote listener.

`com.dotroid.ee.action.UPDATES` does not resolve. Tapping "App B UPDATES" left `com.dotroid.ee.integrationlab/.MainActivity` in the foreground.

No event name from App B was observed, so none was invented. Sequence tracking, gap handling, paginated replay, and journal reconciliation were not run. The local sequence and replay policies inside App A were exercised only as local unit and runner checks, which are not App B proof. See report 10 for the runner line that is explicitly local.
