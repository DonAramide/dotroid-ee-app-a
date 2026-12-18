# MASTER R2 E2E Progress Register

App A: `D:\iips\dotroidEeApp` branch `r2/final-e2e-qualification` (`6f83c3c` r1 baseline, `85af116` R2 integration)
App B: `C:\dev\dotroid-emv-engine` `feat/ee-phase8b-remediation` (`1423f8b`, addendum `7d1ac6a`)
Device: MP45P HE8558H000567

| Phase | Title | Status | Notes |
|-------|-------|--------|-------|
| R2.0 | Baseline and artifacts | **PASS** | Bundle `9c015e1d…` and SUMS 33/33 match; device APK equals bundle `8b059f0a…`; signer `da2fed50…`. App A recovered at `D:\iips\dotroidEeApp` and backed up. Matrix addendum written. |
| R2.1 | SDK upgrade 0.5.1-e32-lab | **PASS** | Unit tests 21/21; lab and untrusted flavors build |
| R2.2 | Three-plane Binder | **PASS (probe)** | `CONNECTED` 3/3, `auth=CERTIFICATE_MATCH`, protocol 1001, `version=0.5.1-e32-lab`. Closes r1 B-04 (entry auth). Full t01 run pending device. |
| R2.3 | SETTINGS | **PASS (probe)** | Token-gated launch. Token-replay test (t04) pending device. |
| R2.4 | Synthetic PAY NGN 500000 | IN PROGRESS | First submit rejected by App B metadata allowlist (App A defect, fixed). Rerun (t03) pending device. |
| R2.5 | UPDATES / replay | **PASS (launch)** | Replay of events (t03) pending device |
| R2.6 | Topwise discovery | **PASS** | RR-01 closed; `discoverAdapters` = 1; HAL handshake `initOk=true`, MP45P fw 2.1.69, `AVAILABLE` |
| R2.7 | Physical HIL / test-card detection | READY, NOT_RUN | Hardware readiness established. Needs operator with a LAB test card (t07 `-e detect true`). |
| R2.8 | Integrated PAY + hardware | NOT_RUN | `CARD_PRESENT_ENABLED=false` keeps card-present payment closed; only non-financial detection is authorised |
| R2.9 | Process-death recovery | NOT_RUN | t03, then `am force-stop com.dotroid.ee`, then t06 |
| R2.10 | Cross-process security | NOT_RUN | Untrusted twin built (`com.dotroid.ee.integrationlab.untrusted`); t05/t08 pending device |
| R2.11 | Regression | NOT_RUN | `GenuineSdkBinderProbeTest` 2/2 PASS on 0.5.1 (11:06) |
| R2.12 | Final matrix / JSON | NOT_STARTED | |
| R2.13 | Packaging / window closure | NOT_STARTED | RR-03 |

**Blocker at 11:3x:** the MP45P dropped to `adb offline` and needs physical reconnection or re-authorisation.

Last updated: 2026-12-18
