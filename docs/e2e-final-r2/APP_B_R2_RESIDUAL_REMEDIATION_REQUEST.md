# App B R2 Residual Remediation Request

Date: 2026-12-18
Raised by: App A R2 qualification
Target: App B / Topwise adapter owner

| ID | Severity | Status | Item | Evidence | Requested action |
|----|----------|--------|------|----------|------------------|
| RR-01 | Blocker | **CLOSED 2026-12-18** (owner-authorised) | Topwise adapter `0.4.0-phase3c3` built with empty `LAB_TRUSTED_EE_DIGESTS` | `06_R2_TOPWISE_DISCOVERY.md` | Done: rebuilt from `72f0288` with `dotroid.lab.ee.digests=da2fed50…`, same key `7a9ff20e…`, `adb install -r`, data preserved. APK `e177645d…` |
| RR-02 | Documentation | Open (addendum written) | Phase 8B matrix header 31/0/1/8 disagrees with rows 34/0/1/5 | App B `10A_PHASE8B_MATRIX_RECONCILIATION_ADDENDUM_2026-12-18.md` (`7d1ac6a`) | Accept the addendum; rows are authoritative |
| RR-03 | Closure | Open | LAB synthetic window is build-time only (`LAB_SYNTHETIC_EXECUTION_ENABLED`) | Phase 8B docs | Provide an approved LAB build with `dotroid.lab.synthetic.enabled=false` (same signer, in-place) to close the window |
| RR-04 | Minor | Open | r2 `PUBLIC_API_INVENTORY.json` still lists `mavenCoords …:0.5.0-e32` | `01_R2_SDK_UPGRADE.md` | Regenerate the inventory for 0.5.1-e32-lab |
| RR-05 | Test coverage | Open | `MockPaymentProcessor` always approves in the LAB build; synthetic decline is not reachable through the public contract | `ee-processor-mock/.../MockPaymentProcessor.kt` (`approve = true`) | Provide a LAB-only, allowlisted decline trigger (e.g. a reserved amount) so App A can qualify the decline path |
| RR-06 | Robustness | Open | When `:ee` runs without a foreground client, the adapter it binds is killed by `lowmemorykiller` during `initializeAdapter` (418 MB device) | `evidence/R2_06_discovery_after_rr01_logcat.txt` | Consider `BIND_IMPORTANT`/foreground-service binding for the adapter connection, or document that discovery requires a foreground client |
| RR-07 | Provenance | Open | Adapter `0.4.0-phase3c3` was installed from an uncommitted-equivalent build; `5d70385` alone does not compile | `06_R2_TOPWISE_DISCOVERY.md` | Record `72f0288` as the adapter baseline in App B provenance; keep `dist/adapter-rr01` |
| RR-08 | **High** | Open | `cancelTransaction` on an APPROVED request returns `success=true` and relabels it CANCELLED without a reversal (`PaymentOrchestrator.cancel()`) | `04_R2_SYNTHETIC_PAY.md`, `evidence/R2_t03_*.log` | Reject cancel of a terminal APPROVED request (or route it to an explicit void/reversal flow) and keep the APPROVED state |
| RR-09 | Medium | Open | The callback passed to `submitTransaction` is accepted but never registered (`PaymentHostService.submitTransaction`); it receives 0 events. A requestId-filtered listener cannot be pre-registered (`NOT_FOUND 2006`) | `04`, `05`, `evidence/R2_t03_*.log`, `evidence/R2_t04_*.log` | Register the submit callback for that request, or remove the parameter and document app-wide listeners |
| RR-10 | Hardware | Open | Topwise ICC reader senses the LAB card (`isExist`) but every reset/ATR fails (`icc isExist but reset confirmation failed; continue`, ×197 and ×144); no detection event reaches App B. One hot-insert run produced no presence | `07_R2_PHYSICAL_HIL.md`, `evidence/R2_07_contact_detection_summary.md` | Verify the reset path with a known-good LAB EMV card and the vendor test app; if it reproduces, investigate the adapter's ICC power-up/reset parameters (no kernel change) |
| RR-11 | Note | Open | App A (trusted), the untrusted twin and the App B LAB APK all use the same local debug certificate `da2fed50…` | `dist/e2e-final-r2/SHA256SUMS.txt`, `10_R2_CROSS_PROCESS_SECURITY.md` | Acceptable for LAB only; use distinct signing keys before any partner or production qualification |

No App B source was modified from App A. RR-01 changed only a Gradle property at adapter build time.
