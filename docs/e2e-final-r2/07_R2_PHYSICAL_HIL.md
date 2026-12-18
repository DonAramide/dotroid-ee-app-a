# 07 — R2 Physical HIL: LAB Test-Card Contact Detection

Date: 2026-12-18
Device: Topwise MP45P `HE8558H000567`, firmware 2.1.69
Adapter: `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` RR-01 LAB build `e177645d…` (signer `7a9ff20e…`)
Test: `t07_adapterAndEntrySession -e detect true -e technologies CONTACT`
Authorisation: RR-01 condition 10, non-financial LAB test-card detection only. No PIN, no
transaction, no card data recorded.

## Hardware readiness (precondition)

`discoverAdapters` = 1, HAL handshake `initOk=true`, `AVAILABLE` (see `06_R2_TOPWISE_DISCOVERY.md`).

## Entry-session lifecycle

| Call | Result |
|------|--------|
| `openEntrySession` | PASS |
| `getSupportedEntryTechnologies` | PASS |
| `readNonFinancialStatus` | PASS |
| `startDetection(CONTACT)` | PASS |
| `cancelDetection` | PASS |
| `requestSafeCleanup` | PASS |
| `releaseSession` | PASS (adapter logs `session stopped`, ICC and RF resources released) |

`CONTACTLESS` returns `UNSUPPORTED_ENTRY_TECHNOLOGY`, consistent with the MP45P capability record
(only CONTACT detection is hardware-verified). App A now takes technologies from the
`technologies` test argument instead of always requesting both.

## Detection runs

| Run | Window | Slot at open | Operator action | ICC reader result |
|-----|--------|--------------|-----------------|-------------------|
| 1 | 22:25:58–22:26:43 (45 s) | card pre-inserted | none | `isExist` true; reset/ATR failed ×197 |
| 2 | 22:38:57–22:39:42 (45 s) | empty | card inserted fully (operator-confirmed); host adb dropped ~22:39:23, test completed on device | no presence reported |
| 3 | 22:45:29–22:46:29 (60 s) | empty | card not inserted (operator-confirmed) — negative control | no presence (correct) |
| 4 | 22:48:35–22:49:20 (45 s) | card pre-inserted | none | `isExist` true after 112 ms; reset/ATR failed ×144 |

## Findings

- Physical contact presence sensing works and reproduces (runs 1 and 4). The empty slot gives no
  false presence (run 3).
- No ATR was obtained in any run: the adapter logs `icc isExist but reset confirmation failed;
  continue` on every poll. No detection event reached App B or App A.
- Run 2 (card inserted after detection started) produced no presence. It is a single data point
  with a concurrent USB disturbance, so hot-insert is not concluded as a defect.
- The LAB card's provenance was not confirmed as known-good, so the reset failure cannot yet be
  attributed to the card or to the adapter. Recorded as RR-10.

The vendor SDK, certified EMV kernel and adapter hardware implementation were not modified.

Result: **PARTIAL** — hardware readiness and presence sensing PASS; card ATR / detection event NOT achieved.

Evidence: `evidence/R2_07_contact_detection_summary.md`, `evidence/R2_t07_adapterAndEntrySession*.log`
(vendor TMS telemetry removed; 12–19 digit numbers redacted).
