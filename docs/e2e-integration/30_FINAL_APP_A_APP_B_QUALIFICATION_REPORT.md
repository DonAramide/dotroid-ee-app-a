# 30 — Final App A / App B qualification report (resume)

**Verdict:** APP_A_APP_B_E2E_LAB_QUALIFICATION_PARTIAL_PASS

**Production:** NOT_AUTHORIZED

Reports 00–20 are unchanged. Report 15 remains the blocked baseline (`APP_A_APP_B_E2E_LAB_QUALIFICATION_BLOCKED`) for the session that had no public SDK on the device. This report closes the later session, in which typed clients ran on HE8558H000567.

The partial-pass rule used here: genuine SDK integration, all three Binder planes connected (after entry-format trust), payment/config API calls, tokenized SETTINGS/UPDATES launch, and the instrumentation probe are evidenced. Remaining blockers are external synthetic payment acceptance, a durable payment journal, payment caller identity (`payapp:uid-*`), trust-spec dual-format conflict, adapter discovery returning zero adapters, and hardware entry. Those blockers keep the programme short of a complete pass.

Functional lab integration and production readiness are separate. Nothing in this report authorizes production.

## Evidence that carries the partial pass

| Item | Observation |
| --- | --- |
| Handover bundle | ZIP SHA-256 `5916d36db01f64753262f0dfc70860db21b083f5896b0b011ac3140ce46a989a` MATCH. Internal sums OK=166 FAIL=0 |
| SDK | `com.dotroid.ee` `0.5.0-e32`. `SdkArtifacts.PRESENT=true`. `assembleLabDebug` BUILD SUCCESSFUL. `:core-model:testDebugUnitTest` PASS |
| Gateway | `PaymentClient` + `ConfigurationClient` + `EeIpcClient` |
| Device | Topwise MP45P HE8558H000567 |
| App B install | In-place to handover APK `7443cdad…` MATCH, then in-place to a trust-provisioned debug rebuild. Signer `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c`. App B was not uninstalled |
| Adapter | `0.4.0-phase3c3` preserved |
| App A | Reinstalled. Signer moved from `452446bf…` to `da2fed50…`. Pin match normalizes colon and hex forms |
| Home (pipe-format trust) | `entry false`, `payment true`, `configuration true`, `ENTRY_AUTH_REJECTED` |
| Probe (entry-format trust) | `CONNECTED` 3/3 planes. Log `dist/e2e/EE_E2E_BINDER_PROBE_ENTRY_TRUST.log`. `connectedLabDebugAndroidTest` 2/2 PASS |
| Submit | Authoritative `PAYMENTS_DISABLED` / `REJECTED` negative control |
| Product UI | SETTINGS and UPDATES launched with engine tokens |

Latest connection enum: CONNECTED (3/3). Payment durable caller auth remains the UID placeholder (B-02).

## Matrix

| | PASS | FAIL | BLOCKED | NOT_RUN | NOT_APPLICABLE |
| --- | --- | --- | --- | --- | --- |
| Report 13 baseline | 4 | 0 | 14 | 17 | 0 |
| Resume, report 29 | 10 | 0 | 15 | 10 | 1 |

Resume PASS rows are SDK resolution, payment bind, configuration bind, schema read, SETTINGS launch, UPDATES launch, and the four preservation controls (no live processor, gates unchanged, kernel unchanged, no sensitive data in the evidence). Details are in report 29.

## Blockers still open

| ID | Blocker | Report |
| --- | --- | --- |
| B-01 | External submit still hits `PAYMENTS_DISABLED`. No `ACCEPTED`, no events | 23, remediation |
| B-02 | `resolveCaller()` still uses `payapp:uid-$uid`, `lab-unsigned`, and a fixed privilege set | 28, remediation |
| B-03 | Payment journal still in memory. Durable recovery BLOCKED | 27, remediation |
| B-04 | Entry parser expects `package=sha256`. Payment spec is pipe-form. `ENTRY_AUTH_REJECTED` | 21, 25, remediation |
| B-05 | `ConfigurationClient` has no `resetConfiguration` wrapper (`CLIENT_WRAPPER_GAP`) | 22, remediation |

Hardware card detection stays BLOCKED until entry auth succeeds. QuickMic is NOT_APPLICABLE.

## Preservation

No live NIBSS, Interswitch, Kimono, or RexConnect transaction was attempted. The EMV kernel was not modified. The probe log does not contain a PAN, track, PIN, key, or launch-token value. `PRODUCTION_QUALIFIED` was not enabled.

## Artifacts

| Path | Role |
| --- | --- |
| `docs/e2e-integration/21`–`28` | Phase evidence |
| `docs/e2e-integration/29_UPDATED_E2E_ACCEPTANCE_MATRIX.md` | Resume matrix |
| `docs/e2e-integration/APP_B_E2E_REMEDIATION_REQUEST.md` | App B acceptance tests |
| `dist/e2e/EE_E2E_BINDER_PROBE.log` | Sanitized probe log |
| `dist/e2e/ui-after-connect.xml` | Home hierarchy after Connect |
| `dist/e2e/TEST_RESULTS.json` | Verdict and counts |

Await owner acceptance of this partial lab result. The next implementation step is the App B remediation, not a production gate change.
