# 14 — App A R2 Final End-to-End Qualification Report

Date: 2026-12-18
Directive: APP_A_R2_FINAL_E2E_QUALIFICATION_APPROVED

## Verdict

**R2 PARTIAL PASS.** App A's integration with App B SDK `0.5.1-e32-lab` is qualified on the
Topwise MP45P across the Binder, configuration, SETTINGS, synthetic PAY, UPDATES/replay,
discovery, process-death recovery, security and regression workstreams. A complete PASS is not
declared because:

1. Physical HIL did not obtain a card ATR / detection event (R2.7c, RR-10).
2. Two App B lifecycle defects were found: cancel relabels an APPROVED request (RR-08, high) and
   the submit callback receives no events (RR-09).
3. The synthetic decline path is unreachable with the LAB mock processor (RR-05).
4. The LAB synthetic window cannot be closed without an approved App B build (RR-03).
5. Integrated card-present PAY is gated off by design (R2.8).

Matrix: PASS 18 / FAIL 2 / BLOCKED 2 / NOT_RUN 3 (`12_R2_FINAL_ACCEPTANCE_MATRIX.md`).

## What changed in App A

- Recovered the authoritative source (`D:\iips\dotroidEeApp`, original `b9048bf`, r1 genuine SDK
  integration preserved as `6f83c3c`). App A was not recreated.
- SDK `0.5.1-e32-lab` from the r2 bundle; `resetConfiguration` wired to the genuine API.
- App A defect fixed: business metadata key `description` → `notes` (App B allowlist).
- Entry technologies are now configurable (`technologiesFrom`), default unchanged.
- R2 instrumentation suite `R2QualificationTest` (t01–t08) and `tools/run_r2_test.ps1`.

## What changed outside App A

- RR-01 (owner-authorised): Topwise adapter rebuilt from `72f0288` with only the LAB trust digest
  property set, signed with the original key `7a9ff20e…`, updated in place with `adb install -r`,
  data kept. APK `e177645d…`.
- App B: matrix reconciliation addendum only (`7d1ac6a`). No App B source was modified, and App B
  was not reinstalled, uninstalled or cleared.

## Safety compliance

| Constraint | Status |
|-----------|--------|
| `PAYMENTS_DISABLED=true`, `CARD_PRESENT_ENABLED=false`, `PRODUCTION_QUALIFIED=false` | Preserved (t01 `getCapabilities`) |
| No live transactions, production processors, real card/PIN data, key injection | Complied; MOCK_PROCESSOR only, `[LAB]` results |
| No CONFIG_WRITE grant, wildcard trust, App B or adapter trust bypass | Complied |
| Untrusted twin never authorised | Complied |
| No uninstall, data clear, factory reset, remote push, production deployment | Complied |
| No keystores, private keys, card data or launch-token values in evidence | Scanned: 0 hits (12–19 digit numbers redacted, vendor TMS telemetry removed) |
| Historical reports unchanged | `docs/e2e-integration/00`–`30`, App B phase 8B reports unmodified |

## Deliverables

- `docs/e2e-final-r2/00`–`14`, `R2_ACCEPTANCE_MATRIX.json`, `MASTER_R2_E2E_PROGRESS_REGISTER.md`
- `docs/e2e-final-r2/APP_B_R2_RESIDUAL_REMEDIATION_REQUEST.md` (RR-01 closed; RR-02–RR-11 open)
- `docs/e2e-final-r2/evidence/` (sanitized logs, regression outputs)
- `dist/e2e-final-r2/` with `SHA256SUMS.txt`

## Owner decisions requested

1. Accept or reject this PARTIAL PASS.
2. Route RR-08 and RR-09 to App B, and RR-10 to the adapter/hardware owner.
3. Approve an App B LAB build with synthetic execution off to close the window (RR-03).
4. Optionally supply a known-good LAB EMV card to rerun R2.7c.

Work stops here pending owner acceptance.
