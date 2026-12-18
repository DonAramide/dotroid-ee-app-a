# E2E evidence package

This folder holds hashes and copies of the APKs that were already installed on the MP45P. The APK files are gitignored. Reports are in `docs/e2e-integration/`.

Installation, trust, and reproduction steps are in `docs/e2e-integration/14_BUILD_AND_DEPLOYMENT_MANIFEST.md`.

Public SDK artifacts are not in this folder. Do not treat the copied `0.5.0-e32` APK as a source-matched engine build.

Baseline verdict (reports 00–15): APP_A_APP_B_E2E_LAB_QUALIFICATION_BLOCKED

Resume verdict (reports 21–30, device HE8558H000567): APP_A_APP_B_E2E_LAB_QUALIFICATION_PARTIAL_PASS

Production: NOT_AUTHORIZED. Counts and the probe log are in `TEST_RESULTS.json` and `EE_E2E_BINDER_PROBE.log`.
