# 00 — R2 Baseline and Artifact Verification

Date: 2026-12-18
Device: Topwise MP45P, serial `HE8558H000567`, build `Z3326AE_ETRANZACT_MP45P_TSEC_V2.0.5_user`

## App A baseline (recovered)

| Check | Result |
|-------|--------|
| `C:\dev\dotroid-ee-app-a` | Contains only `dist\` handover zips and these R2 docs (initial location). It is **not** the source tree. |
| Authoritative App A source | **`D:\iips\dotroidEeApp`**, remote `https://github.com/DonAramide/dotroid-ee-app-a.git`, located through the agent project history (`D-iips-dotroidEeApp`) |
| History | `b9048bf` (original implementation) then `300efc7` (blocked baseline). The r1 genuine SDK integration (0.5.0-e32) and resume evidence 16–30 were **uncommitted** in the working tree. |
| Preservation | Lossless backup at `D:\iips\dotroidEeApp-backups\2026-12-18-pre-r2\`: `dotroidEeApp-300efc7.bundle` (all refs), `uncommitted-tracked.patch`, `untracked.tgz`, `untracked-files.txt`. Then committed locally on branch `r2/final-e2e-qualification` as `6f83c3c` (no push). |
| R2 integration commit | `85af116`: SDK 0.5.1-e32-lab, `resetConfiguration` wired, `businessMetadata` key fix, R2 instrumentation suite |
| `com.dotroid.ee.integrationlab` on device at R2 start | Not installed (removed after the r1 session). Installed fresh in R2. |

Reports `docs/e2e-integration/00`–`30` and `dist/e2e/*` are unchanged historical evidence.

## App B r2 bundle

| Artifact | SHA-256 | Result |
|----------|---------|--------|
| `dotroid-ee-app-b-integration-bundle-r2.zip` | `9c015e1d2083e77d0fc6342683d5f612ecf203cabe8d30bf8767cdd2743b6bce` | MATCH |
| Internal `SHA256SUMS.txt` | 33 entries | 33/33 MATCH |
| `apk/dotroid-ee-lab.apk` | `8b059f0a534cec52a039eab0304cd3c7c55ab597ae212a2cf2c8cfd834c14a6a` | MATCH |
| APK pulled from device (`/data/app/com.dotroid.ee-*/base.apk`) | `8b059f0a534cec52a039eab0304cd3c7c55ab597ae212a2cf2c8cfd834c14a6a` | Identical to bundle |
| APK v2 signer certificate | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` | MATCH (bundle and device) |
| `ee-payment-api.aar` | `4e97831143d8bd187547a30e349989e566fa6289c1e8004a89cfbc368f08ee46` | Listed in SUMS |
| `ee-payment-client.aar` | `c48c21d504941d09e1695b0461af4f8fee59d99a1b358b6bf4346632bf252e07` | Listed in SUMS |
| `ee-ipc-api.aar` | `9abe88ee1db1b78652fd55444c8fae5152e435e2af5f1883318f0fb6043f0dc9` | Listed in SUMS |
| `ee-ipc-client.aar` | `bca376f402b4fef3c5aaf8fcc89845e68db7c5e6cd0116221b7a82a1a759d0fc` | Listed in SUMS |

## Installed packages

| Package | Version | Notes |
|---------|---------|-------|
| `com.dotroid.ee` | `0.5.1-e32-lab` (versionCode 2) | Updated in place 2026-12-17 23:04:54. Data not cleared. |
| `com.dotroid.ee.adapter.topwise` | `0.4.0-phase3c3` (versionCode 1) | Built with empty `LAB_TRUSTED_EE_DIGESTS`; see `06_R2_TOPWISE_DISCOVERY.md` |

No reinstall, uninstall, or data clear was performed during R2.0.

## Provenance

- App B repo: `C:\dev\dotroid-emv-engine`, branch `feat/ee-phase8b-remediation`
- Implementation `af5cf83`, docs `83f1097`, head `1423f8b`
- Production gates (source): `PAYMENTS_DISABLED=true`, `CARD_PRESENT_ENABLED=false`, `PRODUCTION_QUALIFIED=false`
- LAB synthetic execution: enabled in this LAB APK (`-Pdotroid.lab.synthetic.enabled=true`); forced false in release builds

## Matrix reconciliation

See App B `docs/app-b-aidl/phase8b/10A_PHASE8B_MATRIX_RECONCILIATION_ADDENDUM_2026-12-18.md`.
Effective totals from row count: **PASS 34 / FAIL 0 / BLOCKED 1 / NOT_RUN 5**. The stated
31/0/1/8 was a hand-entry error. The historical report is unmodified.

Evidence: `evidence/R2_00_device_packages.txt`
