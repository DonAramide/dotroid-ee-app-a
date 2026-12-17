# 08 — Topwise MP45P hardware qualification report

**Status:** NOT_RUN  
**Reason:** synthetic Binder qualification has not passed, so card detection was not started.

## Device recorded before any card test

| Item | Value |
| --- | --- |
| Model | Topwise MP45P |
| Serial | HE8558H000567 |
| Android | 8.1.0, API 27 |
| Firmware display id | `Z3326AE_ETRANZACT_MP45P_TSEC_V2.0.5_user` |
| Fingerprint suffix | `test-keys` |
| Security patch | 2019-08-05 |
| SoC | mt6739 |
| Adapter | `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` |

The adapter package requests Topwise CLOUDPOS contact, contactless, magnetic, and EMVL2 permissions. Those grants belong to the adapter. App A does not hold them and did not open an entry session.

## Checks required before a card test

| Check | Result |
| --- | --- |
| Firmware identity recorded | yes |
| Adapter version recorded | yes |
| Hardware capability discovery through IEEManager | NOT_RUN |
| Hardware ownership and arbitration | NOT_RUN |
| Production switch path proven disabled | NOT_RUN. No processor client exists in App A, and App B source was not opened. |
| Selected scenario cannot submit a live financial request | The only payment attempt in App A returned NOT_SUBMITTED with no Binder call. A card-present scenario was not selected. |
| PIN acquisition | not enabled. QuickMic was not implemented. |

No test card was presented. Contact, contactless, and magnetic detection were not run. No PAN, track, PIN, PIN block, CVV, key, or raw EMV buffer was read or logged. The certified kernel was not modified. App B was not asked to acquire the reader.

Payment-orchestrator hardware detection and non-financial entry detection are both NOT_RUN. They are separate future tests and neither is a pass.
