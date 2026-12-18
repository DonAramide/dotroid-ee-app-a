# 29 — Updated E2E acceptance matrix

**Date:** 2026-12-17  
**Baseline (report 13, preserved):** PASS 4, FAIL 0, BLOCKED 14, NOT_RUN 17  
**Resume result:** PASS 10, FAIL 0, BLOCKED 15, NOT_RUN 10, NOT_APPLICABLE 1  
**Verdict input:** `APP_A_APP_B_E2E_LAB_QUALIFICATION_PARTIAL_PASS`  
**Production:** NOT_AUTHORIZED

Report 13 is unchanged. Rows below repeat that baseline and add the resume result from the HE8558H000567 session in reports 21–28. PASS is used only where this session recorded the required fact. `PAYMENTS_DISABLED` on submit is a negative control and stays BLOCKED for purchase success. Entry `AUTH_REJECTED` with payment and configuration up is partial connectivity, so the entry row stays BLOCKED. Process-death recovery stays BLOCKED because the journal is still in memory. QuickMic is the only NOT_APPLICABLE row (E2E-036, added beside the original 35).

| ID | Requirement | Baseline | Resume | Evidence |
| --- | --- | --- | --- | --- |
| E2E-001 | Authoritative provenance | BLOCKED | BLOCKED | Handover ZIP `5916d36d…` MATCH and source tip `2c80699` are recorded. Packaging tree was dirty. Trust-provisioned App B rebuild SHA-256 was not captured |
| E2E-002 | Installed App B matches the selected implementation | BLOCKED | BLOCKED | First in-place file `7443cdad…` MATCH. A later trust-provisioned rebuild replaced it. That rebuild's digest is not in the evidence set |
| E2E-003 | Public SDK dependencies resolve | BLOCKED | PASS | `SdkArtifacts.PRESENT=true`. Home shows SDK RESOLVED `0.5.0-e32`. Probe `getServiceInfo` returned version `0.5.0-e32`. Unit tests and `assembleLabDebug` succeeded |
| E2E-004 | Mutual LAB trust | BLOCKED | BLOCKED | App A pin matched (`certificateTrusted`). Payment `resolveCaller()` still returns `payapp:uid-$uid` / `lab-unsigned`. Entry auth rejected. Finding B-02, B-04 |
| E2E-005 | Unauthorized application rejected | NOT_RUN | NOT_RUN | `com.dotroid.ee.integrationlab.untrusted` was not installed |
| E2E-006 | Entry plane bound | BLOCKED | BLOCKED | `entry=false`, `ENTRY_AUTH_REJECTED`. Pipe spec versus `package=sha256` parser. Finding B-04 |
| E2E-007 | Payment plane bound | BLOCKED | PASS | `payment=true` on Home and in the probe. Bind is not durable caller auth (B-02) |
| E2E-008 | Configuration plane bound | BLOCKED | PASS | `configuration=true`. `getConfigurationSchema` PASS |
| E2E-009 | Protocol negotiation | NOT_RUN | NOT_RUN | `negotiateProtocol` was not invoked. `getServiceInfo` reported protocol `1001`. No `PROTOCOL_REJECTED` on the payment plane |
| E2E-010 | Actual public API inventory | BLOCKED | BLOCKED | Source catalog is SDK `0.5.0-e32` (report 17). Runtime covered five method names. Full inventory was not dumped from the device |
| E2E-011 | Configuration schema read from App B | NOT_RUN | PASS | `getConfigurationSchema category=PASS schemaChars=965` |
| E2E-012 | Authorized configuration applied and read back | NOT_RUN | NOT_RUN | Apply was not called. `resetConfiguration` is `CLIENT_WRAPPER_GAP` and was not invoked |
| E2E-013 | App B SETTINGS exercised | BLOCKED | PASS | `SETTINGS launched=true` with an engine-issued token. Token not logged. Settings screen contents not inventoried |
| E2E-014 | App B accepts a synthetic payment | NOT_RUN | BLOCKED | `resultCode=REJECTED`, `PAYMENTS_DISABLED`, `launchRequired=false`, no events. Negative control evidenced. Purchase success blocked (B-01) |
| E2E-015 | PAY activity through the approved launch contract | NOT_RUN | NOT_RUN | `createPaymentLaunchDescriptor` was not called |
| E2E-016 | Payment launch replay rejected | NOT_RUN | NOT_RUN | No payment launch descriptor was issued |
| E2E-017 | App B UI shows frozen configuration | NOT_RUN | NOT_RUN | SETTINGS launched. Frozen snapshot not observed |
| E2E-018 | Non-financial test-card detection | NOT_RUN | BLOCKED | Entry auth rejected. No card presented |
| E2E-019 | Payment-orchestrator card detection | NOT_RUN | BLOCKED | Same entry blocker. `CARD_PRESENT_ENABLED` remains false |
| E2E-020 | Genuine payment callbacks | NOT_RUN | NOT_RUN | No `onPaymentEvent` line. Submit did not reach `ACCEPTED` |
| E2E-021 | App B UPDATES exercised | BLOCKED | PASS | `UPDATES launched=true`. Token not logged. Journal view not inventoried |
| E2E-022 | Event replay | NOT_RUN | NOT_RUN | `replayEvents` was not called |
| E2E-023 | Synthetic approval | NOT_RUN | BLOCKED | No `ACCEPTED` outcome (B-01) |
| E2E-024 | Synthetic decline | NOT_RUN | BLOCKED | Gate rejection is not a processor decline |
| E2E-025 | Unknown outcome blocks a second submission | NOT_RUN | BLOCKED | No unknown outcome. Journal persistence not evidenced (B-03) |
| E2E-026 | Duplicate request does not duplicate execution | NOT_RUN | BLOCKED | Duplicate pair not run. In-memory journal (B-03) |
| E2E-027 | Process-death recovery | NOT_RUN | BLOCKED | Not executed, and blocked by the in-memory journal (B-03) |
| E2E-028 | Cross-caller isolation | NOT_RUN | NOT_RUN | Partner package not installed. Shared debug signer is not isolation evidence |
| E2E-029 | Every supported public method exercised or dispositioned | BLOCKED | BLOCKED | Runtime PASS: `getServiceInfo`, `getConfigurationSchema`, `createProductUiLaunchDescriptor`. Submit BLOCKED as a negative control. `discoverAdapters` stopped locally because entry was down. `resetConfiguration` is `CLIENT_WRAPPER_GAP`. Remainder NOT_RUN. QuickMic NOT_APPLICABLE |
| E2E-030 | Configuration properties inventoried from the real schema | BLOCKED | NOT_RUN | 965 characters returned and not parsed into a property list |
| E2E-031 | No live processor transaction | PASS | PASS | Submit stopped at `payments_disabled`. No acquirer credential was used |
| E2E-032 | Production gates unchanged | PASS | PASS | `PAYMENTS_DISABLED` rejection and Home `Gate payment false`. `PRODUCTION_QUALIFIED` was not opened |
| E2E-033 | EMV kernel unchanged | PASS | PASS | Kernel sources were not modified |
| E2E-034 | No sensitive payment data in evidence | PASS | PASS | Probe log and Home dump contain no PAN, track, PIN, or key. Token value not logged |
| E2E-035 | Reproducible build and runtime evidence | BLOCKED | BLOCKED | Lab assemble and the probe log exist. Final App A bytes after the pin-normalize rebuild and the trust-provisioned App B bytes were not both hashed |
| E2E-036 | QuickMic | (not in report 13) | NOT_APPLICABLE | No public contract. Home shows `QuickMic NOT_AVAILABLE` |

## Count check

| Set | PASS | FAIL | BLOCKED | NOT_RUN | NOT_APPLICABLE |
| --- | --- | --- | --- | --- | --- |
| Report 13 baseline (35 rows) | 4 | 0 | 14 | 17 | 0 |
| Resume E2E-001–036 | 10 | 0 | 15 | 10 | 1 |

Resume PASS rows: E2E-003, E2E-007, E2E-008, E2E-011, E2E-013, E2E-021, E2E-031, E2E-032, E2E-033, E2E-034.

`discoverAdapters` logged `category=FAIL` because `requireEntry()` threw `Entry plane is not connected.` That row is E2E-006 BLOCKED. It is not a FAIL in this table.

## Functional integration versus production

Payment and configuration Binder integration ran. Production execution remains NOT_AUTHORIZED. Partial pass is the lab qualification of that split. It is not a complete E2E pass.
