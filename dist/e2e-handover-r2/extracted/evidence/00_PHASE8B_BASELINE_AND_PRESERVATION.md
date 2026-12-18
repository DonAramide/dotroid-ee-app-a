# Phase 8B baseline and preservation

Branch `feat/ee-phase8b-remediation`. Work started at `2c80699` (`feat(ee): ship App A E2E handover SDK surface and token-gated UI launch`). No remote push.

The invoking directive said evidence documents 21 and 30 were not found on that host. This worktree does contain `docs/app-b-aidl/phase1/21_PAYMENT_THREAT_MODEL.md` and `docs/app-b-aidl/phase1.1/30_CONFIGURATION_PRECEDENCE_AND_CONCURRENCY.md`. Implementation followed the embedded Phase 8B directive.

## Gates left closed

| Gate | Value | Where enforced |
|------|-------|----------------|
| `PAYMENTS_DISABLED` | `true` | `ee-app` `defaultConfig` and `release` `buildConfigField`; `EeHostApplication` `check` |
| `CARD_PRESENT_ENABLED` | `false` | same |
| `PRODUCTION_QUALIFIED` | `false` | same |

`EeHostApplication` does not require `LAB_SYNTHETIC_EXECUTION_ENABLED` to be false. The release build type forces that flag to `false` and blanks `LAB_TRUSTED_CALLER_SPEC` and `LAB_TRUSTED_ADAPTER_SPEC`.

Host version is `versionName` / `EE_SERVICE_VERSION` `0.5.1-e32-lab`, `versionCode` 2.

## What changed versus 2c80699

Payment and configuration callers are no longer accepted as `payapp:uid-*` with `lab-unsigned` and a fixed privilege set. The process journal used by `EeHostApplication` is SQLite (`ee_payment_journal.db`) instead of `InMemoryPaymentJournal`. External synthetic execution stays off unless a debug build sets `-Pdotroid.lab.synthetic.enabled=true`, and even then only `MOCK_PROCESSOR` can run. `paymentsDisabled` on `PaymentServiceInfo` stays true.
