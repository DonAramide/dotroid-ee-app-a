# 00 — Authoritative App B Recovery Report

**Date:** 2026-12-17  
**Authorization:** `APP_B_AUTHORITATIVE_RECOVERY_AND_E2E_SDK_HANDOVER_APPROVED`  
**Technology owner:** IIPS  

## Verdict

**AUTHORITATIVE_APP_B_SOURCE_RECOVERED**

## Recovered repository

| Field | Value |
|-------|-------|
| Path | `C:\dev\dotroid-emv-engine` |
| Branch | `feat/ee-payment-engine` |
| HEAD (recovery baseline) | `537c6b39df8c5f86dc0b4317984cd758f8f11d57` |
| HEAD subject | `docs(ee): close Phases 6-7 synthetic qualification and HIL prep` |
| Historical commit match | **YES** — `537c6b3` present and is HEAD |
| Package | `com.dotroid.ee` |
| Programme closure | `docs/app-b-aidl/MASTER_PROGRAMME_CLOSURE.md` |
| Programme verdict | `MASTER_PROGRAMME_DEVELOPMENT_COMPLETE_READY_FOR_OWNER_HIL_AND_GATE_DECISIONS` |

## Worktrees inspected (non-destructive)

| Path | Branch | HEAD | Role |
|------|--------|------|------|
| `C:\dev\dotroid-emv-engine` | `feat/ee-payment-engine` | `537c6b3` | **Authoritative App B payment-engine** |
| `C:\dev\_wt_stage5_emv_engine` | `stage5/pds-ee-provisioning` | `95f6b40` | Older provisioning / EE-03 scaffold — **not** payment-engine |
| `C:\dev\_wt_stage6_emv_engine` | `stage6/ee-provisioning-integration` | `95f6b40` | Stage6 provisioning integration — **not** payment-engine |

## Local branches (relevant)

- `feat/ee-payment-engine` (checked out) — payment IPC v1.1 programme
- `feat/ee-02-scaffold`, `feat/ee-03-transaction-core` — earlier EE scaffolds
- `stage5/pds-ee-provisioning`, `stage6/ee-provisioning-integration` — worktree tips

## Uncommitted work preserved at recovery

At recovery start (not discarded):

| Path | State |
|------|-------|
| `ee-app/.../ConfigurationHostService.kt` | Modified — SensitiveDataGuard on config validate |
| `ee-app/.../PaymentOrchestrator.kt` | Modified — C5 guard integration |
| `ee-app/.../PaymentRecoveryCoordinator.kt` | Modified |
| `ee-app/.../PaymentOrchestratorTest.kt` | Modified |
| `ee-payment-api/.../SensitiveDataGuard.kt` | Untracked (new) |
| `ee-payment-api/.../SensitiveDataGuardTest.kt` | Untracked (new) |
| `docs/app-b-aidl/phase8a/` | Untracked Phase 8A HIL/device evidence |
| `docs/app-b-aidl/phase1b.zip`, `phase6.zip` | Untracked archives |

## Key artefacts located

- `docs/app-b-aidl/` — full phase dossier + `MASTER_PROGRAMME_CLOSURE.md`
- Public modules: `ee-payment-api`, `ee-payment-client`, `ee-ipc-api`, `ee-ipc-client`
- Host app: `ee-app` (`applicationId=com.dotroid.ee`, `versionName=0.5.0-e32`)
- Adapter: `ee-adapter-topwise` (`com.dotroid.ee.adapter.topwise`)
- Prior LAB APKs under `ee-app/build/outputs/apk/` and Phase 8A device compare copies

## Discrepancies vs historical report

| Claim | Actual |
|-------|--------|
| Commit `537c6b3` | Present; is current branch HEAD |
| `MASTER_PROGRAMME_PROGRESS_REGISTER.md` | **Not found as that filename**; closure lives in `MASTER_PROGRAMME_CLOSURE.md` |
| App A path `C:\dev\dotroid-ee-app-a` | **Missing on this host** — bundle produced for later transfer |
| Installed APK provenance | Source tree matches version `0.5.0-e32`; device APK signing may still differ (see release manifest) |

## Actions taken

1. Verified repository, branch, commit, worktrees without destructive Git operations.
2. Preserved all uncommitted implementation and Phase 8A evidence.
3. Proceeded to audit, secure UI launch remediation, SDK build, and handover packaging from this tree.

## Non-actions (per authorization)

- No Phase 0 restart
- No new payment engine
- No remote push
- No destructive install / uninstall on device
- No production gate flips
