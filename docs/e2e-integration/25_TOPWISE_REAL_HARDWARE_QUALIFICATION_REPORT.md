# 25 — Topwise hardware qualification (resume)

**Date:** 2026-12-17  
**Device:** HE8558H000567  
**Card detection:** BLOCKED  
**Production:** NOT_AUTHORIZED

Report 08 remains the NOT_RUN baseline. Card detection was not started. Entry authorization failed before an entry session existed.

## Device and adapter, unchanged

| Item | Value |
| --- | --- |
| Model | Topwise MP45P |
| Serial | HE8558H000567 |
| Android | 8.1.0 / API 27 |
| Firmware | `Z3326AE_ETRANZACT_MP45P_TSEC_V2.0.5_user` |
| Adapter | `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` preserved. Not replaced |

## Why detection did not run

| Check | Result |
| --- | --- |
| Entry plane | `entry=false`, `auth=ENTRY_AUTH_REJECTED` |
| `discoverAdapters` | Logged `category=FAIL` / `IllegalStateException` / `Entry plane is not connected.` Thrown in App A before a Binder call |
| Adapter list from App B | not returned |
| `openEntrySession` / `startDetection` | NOT_RUN |
| Contact, contactless, or magnetic card presentation | NOT_RUN |
| `CARD_PRESENT_ENABLED` | false in the handover gates. Not opened this session |

Hardware card detection is BLOCKED while entry auth is rejected. The local `discoverAdapters` exception is the same blocker. It is not a FAIL of the Topwise adapter and not a FAIL of App A.

Finding B-04 records the cause of the entry rejection: the entry parser expects `package=sha256[;…]`, and the applied lab spec is the payment pipe form. Until entry auth succeeds, capability discovery and non-financial test-card detection stay blocked.

QuickMic is NOT_APPLICABLE. The Home dump shows `QuickMic NOT_AVAILABLE`.

## Verdict

| Claim | Verdict |
| --- | --- |
| Adapter package preserved | EVIDENCED |
| Hardware capability discovery | BLOCKED |
| Non-financial test-card detection | BLOCKED |
| Payment-orchestrator card detection | BLOCKED |
| QuickMic | NOT_APPLICABLE |
| Production | NOT_AUTHORIZED |
