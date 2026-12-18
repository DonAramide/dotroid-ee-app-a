# Master E2E progress register

**Programme:** Dotroid Enterprise EMV Execution Engine  
**Owner authorization:** APP_A_APP_B_E2E_INTEGRATION_AND_CONTROLLED_LAB_QUALIFICATION_APPROVED  
**Opened:** 2026-12-17  
**Baseline verdict (reports 00–15, preserved):** APP_A_APP_B_E2E_LAB_QUALIFICATION_BLOCKED  
**Resume verdict:** APP_A_APP_B_E2E_LAB_QUALIFICATION_PARTIAL_PASS  
**Production:** NOT_AUTHORIZED

Reports 00–15 are unchanged. The table below is that blocked baseline. It is not a resume PASS.

| Phase | State | Record |
| --- | --- | --- |
| 0 Repository and device | Recorded | `00_E2E_REPOSITORY_AND_DEVICE_BASELINE.md` |
| 1 App B version audit | PROVENANCE_UNVERIFIED | `01_APP_B_IMPLEMENTATION_AND_VERSION_AUDIT.md` |
| 2 Public SDK export | BLOCKED, handover written | `02_PUBLIC_SDK_EXPORT_AND_DEPENDENCY_MANIFEST.md` |
| 3 Mutual trust | Not provisioned | `03_MUTUAL_TRUST_PROVISIONING_REPORT.md` |
| 4 Typed Binder | Not implemented | `04_REAL_THREE_PLANE_BINDER_INTEGRATION_REPORT.md` |
| 5 API coverage | NOT_RUN | `05_PUBLIC_API_RUNTIME_COVERAGE_REPORT.md` |
| 6 Settings | NOT_RUN | `06_SETTINGS_E2E_QUALIFICATION_REPORT.md` |
| 7 Synthetic payment | NOT_RUN | `07_PAYMENT_E2E_SYNTHETIC_EXECUTION_REPORT.md` |
| 8 MP45P card detection | NOT_RUN | `08_TOPWISE_MP45P_HARDWARE_QUALIFICATION_REPORT.md` |
| 9 Updates and replay | NOT_RUN | `09_UPDATES_CALLBACK_AND_REPLAY_REPORT.md` |
| 10 SAFE_ONLY | NOT_RUN | `10_SAFE_ONLY_AND_IDEMPOTENCY_E2E_REPORT.md` |
| 11 Recovery | NOT_RUN | `11_PROCESS_DEATH_AND_RECOVERY_QUALIFICATION.md` |
| 12 Security | NOT_RUN | `12_SECURITY_AND_TRUST_QUALIFICATION_REPORT.md` |
| Acceptance | 4 preservation PASS, 0 FAIL, 14 BLOCKED, 17 NOT_RUN | `13_E2E_ACCEPTANCE_MATRIX.md` |
| Package | Hashes and copied APKs, no SDK | `14_BUILD_AND_DEPLOYMENT_MANIFEST.md` |
| Closure | BLOCKED | `15_FINAL_E2E_QUALIFICATION_REPORT.md` |

Baseline at open (reports 00–15): App A commit `b9048bf6098cc36ffb1d18c916740d7a9a4a0e7b`. App B installed version `0.5.0-e32` with source commit unknown. `lab_trust.json` was not modified. `SdkArtifacts.PRESENT` was false.

## Resume (2026-12-17) — A1–A5 evidence

Workspace `D:\iips\dotroidEeApp`, `master` @ `300efc79e068d90e24ef036938f64a4137667cfc`, dirty tree. Remote `github.com/DonAramide/dotroid-ee-app-a`. The Binder sentence in this section is the pre-reconnect record. The device session further down supersedes it.

| Phase | State | Record |
| --- | --- | --- |
| A1 Genuine public SDK | COMPLETE (compile and `:core-model:testDebugUnitTest`; `assembleLabDebug` BUILD SUCCESSFUL). Binder NOT_RUN. | `16_GENUINE_PUBLIC_SDK_INTEGRATION_REPORT.md` |
| A2 Public API reconciliation | COMPLETE in source (46 AIDL methods + QuickMic NOT_APPLICABLE). Runtime coverage NOT_RUN. | `17_PUBLIC_API_RECONCILIATION_REPORT.md` |
| A3 Configuration schema | COMPLETE in source (`APP_B_CONFIGURATION_SCHEMA_v1_46`, 46 keys, 7 legacy NOT_SUPPORTED). Remote schema read NOT_RUN. | `18_CONFIGURATION_SCHEMA_RECONCILIATION_REPORT.md` |
| A4 Device and APK compatibility | EVIDENCE_RECORDED. In-place App B update SAFE (signer match, bytes differ). Install NOT_CONFIRMED (device offline). | `19_DEVICE_AND_APK_COMPATIBILITY_REPORT.md` |
| A5 Mutual LAB trust | EVIDENCE_RECORDED. App A pin written. App B caller spec requested, not applied. `CONFIG_WRITE` not requested. Untrusted package not authorized. Mutual trust NOT_ESTABLISHED. | `20_MUTUAL_LAB_TRUST_PROVISIONING_REPORT.md` |
| App B provisioning request | REQUEST_ONLY | `APP_B_LAB_TRUST_PROVISIONING_REQUEST.md` |

| Resume fact | Value |
| --- | --- |
| Bundle ZIP SHA-256 | `5916d36db01f64753262f0dfc70860db21b083f5896b0b011ac3140ce46a989a` MATCH |
| Internal `SHA256SUMS.txt` | OK=166 FAIL=0 |
| App B source tip | `2c80699` on `feat/ee-payment-engine` |
| Manifest baseline | `537c6b3` (dirty tree at packaging) |
| Packaged App B APK SHA-256 | `7443cdadfdb4124f065d8150d3d2643baeaf9a0f4ea5f20e321087357ffa5d91` |
| SDK | `com.dotroid.ee` `0.5.0-e32`. `SdkArtifacts.PRESENT=true` |
| Gates | `PAYMENTS_DISABLED=true`, `PRODUCTION_QUALIFIED=false`, `CARD_PRESENT_ENABLED=false` |
| App A lab APK SHA-256 | `28c1fbabe1bc7e82727edad1e0cf1190818fd6b91ae1a1a5060041c018d077d6` |
| App A and App B signer | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| Pre-update device App B file | `1a2eafc1948af09dfcc37d916b2a242237574f0b6be19ef033fcf8bb3d4e13c2` |

Phases 4–12 in the baseline table are the reports 00–15 record. Acceptance counts in report 13 were not recomputed. The device session below is the resume qualification.

## Device session (2026-12-17) — reports 21–30

HE8558H000567. App B updated in place to the handover APK (`7443cdad…` MATCH), then in place to a trust-provisioned debug rebuild (digest not captured). Signer `da2fed50…`. Adapter `0.4.0-phase3c3` preserved. App B was not uninstalled. App A was reinstalled after the signer change (`452446bf…` to `da2fed50…`).

`GenuineSdkBinderProbeTest` / `connectedLabDebugAndroidTest`: 2/2 completed, 0 failed, BUILD SUCCESSFUL. Log: `dist/e2e/EE_E2E_BINDER_PROBE.log`.

Displayed enum `UNAUTHORIZED`. Planes: entry false, payment true, configuration true. Authorization `ENTRY_AUTH_REJECTED`. Functional class: PARTIALLY_CONNECTED evidence. Submit `REJECTED` / `PAYMENTS_DISABLED` (negative control; purchase success BLOCKED). SETTINGS and UPDATES `launched=true`. Schema read `schemaChars=965`.

| Phase | State | Record |
| --- | --- | --- |
| Three-plane Binder | PARTIALLY_CONNECTED evidence. Entry BLOCKED | `21_AUTHENTICATED_THREE_PLANE_BINDER_REPORT.md` |
| Settings | Schema read PASS. Launch PASS. Apply NOT_RUN. Reset CLIENT_WRAPPER_GAP | `22_SETTINGS_REAL_E2E_QUALIFICATION_REPORT.md` |
| Payment | Negative control EVIDENCED. Purchase BLOCKED | `23_PAYMENT_REAL_E2E_QUALIFICATION_REPORT.md` |
| Updates, callback, replay | Launch PASS. Callbacks and replay NOT_RUN | `24_UPDATES_CALLBACK_AND_REPLAY_QUALIFICATION_REPORT.md` |
| MP45P card detection | BLOCKED (entry auth) | `25_TOPWISE_REAL_HARDWARE_QUALIFICATION_REPORT.md` |
| SAFE_ONLY and idempotency | BLOCKED | `26_SAFE_ONLY_AND_IDEMPOTENCY_QUALIFICATION_REPORT.md` |
| Durable recovery | BLOCKED (in-memory journal) | `27_PROCESS_DEATH_AND_DURABLE_RECOVERY_REPORT.md` |
| Cross-process security | App A pin EVIDENCED. Mutual durable auth BLOCKED. Isolation suite NOT_RUN | `28_CROSS_PROCESS_SECURITY_QUALIFICATION_REPORT.md` |
| App B remediation | REQUEST_ONLY. Findings B-01–B-05 | `APP_B_E2E_REMEDIATION_REQUEST.md` |
| Acceptance | Resume PASS 10, FAIL 0, BLOCKED 15, NOT_RUN 10, NOT_APPLICABLE 1. Baseline in report 13 unchanged | `29_UPDATED_E2E_ACCEPTANCE_MATRIX.md` |
| Closure | APP_A_APP_B_E2E_LAB_QUALIFICATION_PARTIAL_PASS. Production NOT_AUTHORIZED | `30_FINAL_APP_A_APP_B_QUALIFICATION_REPORT.md` |

Open blockers: external synthetic payment (B-01), payment caller identity placeholder (B-02), in-memory journal (B-03), entry trust pipe-versus-equals format (B-04), `resetConfiguration` client wrapper (B-05). QuickMic remains NOT_APPLICABLE.
