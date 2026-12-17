# 13 — E2E acceptance matrix

**Verdict input:** blocked before typed integration. BLOCKED and NOT_RUN are not PASS.

| ID | Requirement | Result | Evidence |
| --- | --- | --- | --- |
| E2E-001 | Authoritative provenance | BLOCKED | App A `b9048bf` is proven. App B source commit is unknown. Report 00. |
| E2E-002 | Installed App B matches the selected implementation | BLOCKED | Installed `0.5.0-e32` is PROVENANCE_UNVERIFIED. Report 01. |
| E2E-003 | Public SDK dependencies resolve | BLOCKED | Four AARs missing. `SdkArtifacts.PRESENT=false`. Report 02. |
| E2E-004 | Mutual LAB trust | BLOCKED | Trust file still empty. Report 03. |
| E2E-005 | Unauthorized application rejected | NOT_RUN | Untrusted flavor not installed. |
| E2E-006 | Entry plane bound | BLOCKED | Not bound. Report 04. |
| E2E-007 | Payment plane bound | BLOCKED | Not bound. Report 04. |
| E2E-008 | Configuration plane bound | BLOCKED | Not bound. Report 04. |
| E2E-009 | Protocol negotiation | NOT_RUN | No authenticated bind. |
| E2E-010 | Actual public API inventory | BLOCKED | Directive catalog only. Report 05. |
| E2E-011 | Configuration schema read from App B | NOT_RUN | Report 06. |
| E2E-012 | Authorized configuration applied and read back | NOT_RUN | Report 06. |
| E2E-013 | App B SETTINGS exercised | BLOCKED | Action does not resolve. |
| E2E-014 | App B accepts a synthetic payment | NOT_RUN | Historical result is NOT_SUBMITTED. Report 07. |
| E2E-015 | PAY activity through the approved launch contract | NOT_RUN | Direct PAY intent was not used. |
| E2E-016 | Payment launch replay rejected | NOT_RUN | No descriptor issued. |
| E2E-017 | App B UI shows frozen configuration | NOT_RUN | Report 06. |
| E2E-018 | Non-financial test-card detection | NOT_RUN | Report 08. |
| E2E-019 | Payment-orchestrator card detection | NOT_RUN | Report 08. |
| E2E-020 | Genuine payment callbacks | NOT_RUN | Report 09. |
| E2E-021 | App B UPDATES exercised | BLOCKED | Action does not resolve. |
| E2E-022 | Event replay | NOT_RUN | Client replay was blocked locally. |
| E2E-023 | Synthetic approval | NOT_RUN | Report 10. |
| E2E-024 | Synthetic decline | NOT_RUN | Report 10. |
| E2E-025 | Unknown outcome blocks a second submission | NOT_RUN | Report 10. |
| E2E-026 | Duplicate request does not duplicate execution | NOT_RUN | Report 10. |
| E2E-027 | Process-death recovery | NOT_RUN | Report 11. |
| E2E-028 | Cross-caller isolation | NOT_RUN | Report 12. |
| E2E-029 | Every supported public method exercised or dispositioned | BLOCKED | All directive methods remain blocked. Report 05. |
| E2E-030 | Configuration properties inventoried from the real schema | BLOCKED | 52 local names, schema unverified. Report 06. |
| E2E-031 | No live processor transaction | PASS | No submit left App A. No processor credential was used. |
| E2E-032 | Production gates unchanged | PASS | App B source was not present and was not patched. |
| E2E-033 | EMV kernel unchanged | PASS | Kernel sources were not opened or edited. |
| E2E-034 | No sensitive payment data in evidence | PASS | Evidence is package metadata, certificates, and blocked client diagnostics. No PAN, track, PIN, or key. |
| E2E-035 | Reproducible build and runtime evidence | BLOCKED | Device and APK hashes are recorded. A reproducible integrated build does not exist yet. |

Counts: PASS 4, FAIL 0, BLOCKED 14, NOT_RUN 17. The four passes are preservation controls, not integration passes.
