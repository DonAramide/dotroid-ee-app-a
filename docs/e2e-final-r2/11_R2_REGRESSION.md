# 11 — R2 Regression

Date: 2026-12-18 (22:57–23:01), final installed App A lab + androidTest APKs.

| Suite | Result |
|-------|--------|
| `:core-model:test` (`CorePolicyTest`) | 21/21 PASS (`--rerun-tasks`) |
| `GenuineSdkBinderProbeTest` (connected) | 2/2 PASS (first attempt cut off by a transient adb drop; rerun passed) |
| `CrossProcessProbeTest` (connected) | 2/2 PASS |
| `t01_threePlaneBinder` | PASS |
| `t02_configurationPlane` | PASS |
| `t03_syntheticPurchaseLifecycle` | PASS (App B defects RR-08/RR-09 reproduce) |
| `t04_payLaunchAndTokenReplay` | PASS |
| `t05_scopeAndSafetyRejections` | PASS |
| `t08_untrustedCallerRejected` (untrusted twin) | PASS |

Known build limitation: the aggregate `gradlew test` fails offline because `core-storage` needs
`androidx.annotation:annotation-experimental:1.1.0-rc01`, which is not in the local Gradle cache.
It is unrelated to the SDK upgrade.

Historical r1 reports (`docs/e2e-integration/00`–`30`) are unchanged.

Result: **PASS**.

Evidence: `evidence/regression/`
