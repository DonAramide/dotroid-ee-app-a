# 12 — Updates and event replay report

UPDATES shows Room request references, redacted events, unknown outcomes, and connection history. Tabs are local. There is no reader for App B's database.

Replay asks for `afterSequenceExclusive` and `maxEvents` and is blocked with the SDK error. The local `ReplayPager` and `EventSequenceTracker` are unit tested: gaps do not advance the contiguous cursor, duplicates are ignored, and pages expose `hasMore`.

Status search is blocked the same way. Unknown outcomes stay unresolved. Process start reconnects only for the LAB flavor when saved references exist, and that reconnect cannot submit a payment.

Open App B UPDATES uses `com.dotroid.ee.action.UPDATES` when it resolves.

No callback stub is registered, because the AIDL callback class is not on the classpath. Exactly-once delivery is not claimed.
