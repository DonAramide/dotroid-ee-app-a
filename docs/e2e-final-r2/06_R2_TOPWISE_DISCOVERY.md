# 06 — R2 Topwise Adapter Discovery and RR-01 Remediation

Date: 2026-12-18
Result: **PASS**. The adapter is discovered, mutually authenticated, HAL handshake initialised and registered AVAILABLE.

## Before RR-01 (App B side, no App A)

- App B resolved and bound `com.dotroid.ee.adapter.topwise/.TopwiseAdapterBindService`, so the App B-side adapter pin `7a9ff20e…d32d` is effective.
- The adapter rejected the first HAL call:
  `HAL_HANDSHAKE_EXCEPTION … SecurityException:2002:missing_lab_trust_digests`
- Cause: the installed adapter was built with an empty `LAB_TRUSTED_EE_DIGESTS` (`dotroid.lab.ee.digests`). It fails closed, which is correct behaviour.
- Evidence: `evidence/R2_06_discovery_logcat_2026-12-18.txt`

## RR-01 authorisation conditions and how each was met

| # | Condition | Result |
|---|-----------|--------|
| 1 | Verify the authoritative adapter source and preserve the baseline | Installed APK `c0124081…6bea` is byte-identical to `C:\dev\dotroid-emv-engine\ee-adapter-topwise\build\outputs\apk\debug\ee-adapter-topwise-debug.apk` (built 2026-12-17 08:48). Baseline APK pulled to `dotroid-emv-engine\dist\device-adapter-installed-0.4.0-phase3c3.apk`. Source rebuilt in an isolated worktree `D:\wt\dotroid-adapter-rr01` at **`72f0288`**. `5d70385` alone does not compile because the capability registry lands in `ea63958`. The LF checkout reproduces the baseline content: 23 of 24 entries identical; the remaining dex differs only in register allocation of `FixtureCapabilityLoader.defaultFixtures()` (non-adapter fixture, identical constants and method set). |
| 2 | Verify the actual App B signing certificate | Device APK `/data/app/com.dotroid.ee-*/base.apk` signer = `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` (`apksigner`) |
| 3 | Original adapter signing key available and matching | `ee-adapter-topwise/dotroid-test-release.keystore`, alias `test_alias`, SHA-256 `7A:9F:F2:0E:…:D3:2D`, equal to the installed adapter signer `7a9ff20e…d32d`. Passwords were read from the gitignored `lab-signing.local.properties` and not printed. |
| 4 | Modify only the required LAB trust configuration | No source edit. Single Gradle property: `-Pdotroid.lab.ee.digests=da2fed50…bb1c`. Entry diff against the baseline rebuild: only the dex containing `com.dotroid.ee.adapter.topwise.BuildConfig` changed, with `LAB_TRUSTED_EE_DIGESTS = "da2fed50…bb1c"`. |
| 5 | Preserve vendor SDK, certified EMV kernel and hardware implementation | No changes to `libs/T1_V2_20241213.jar`, HAL, kernel or hardware code. `TEST_ONLY_ADAPTER=true` and channel policy `DEVELOPMENT,LAB` unchanged. Release builds still force blank digests. |
| 6 | Record APK SHA-256, signer, version and source commit | See table below |
| 7 | Signer-compatible in-place update with `adb install -r` | `Performing Streamed Install / Success` |
| 8 | No uninstall, no data clear | `firstInstallTime=2026-12-17 11:22:40` unchanged; `lastUpdateTime=2026-12-18 10:35:46`; same `dataDir` |
| 9 | Requalify discovery, authentication, handshake, capabilities | See requalification below |
| 10 | Test-card detection only after hardware readiness | Readiness established (`healthState=AVAILABLE`). Detection is run as a separate, operator-attended step (R2.7). |

### Corrected adapter

| Field | Value |
|-------|-------|
| File | `dotroid-emv-engine\dist\adapter-rr01\ee-adapter-topwise-0.4.0-phase3c3-rr01-lab.apk` |
| SHA-256 | `e177645da899dd4e656490907d51abdec052175f8f42aced4025418e8f1f51f2` (identical on device after install) |
| Signer | `7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d` |
| Version | `0.4.0-phase3c3`, versionCode 1, debuggable LAB build |
| Source | `dotroid-emv-engine@72f0288` plus `-Pdotroid.lab.ee.digests=da2fed50…bb1c` |

## Requalification

### Shell-started App B, no foreground client (10:36)

Mutual authentication and `getHalProtocolVersion` passed, so the failure moved on to `initializeAdapter`. The adapter
process was then killed by `lowmemorykiller` (`adj 800`, "medium memory pressure"; the MP45P has 418 MB RAM),
causing `DeadObjectException` in a restart loop. Cause: environment and process priority. A background `:ee`
started from the shell has no foreground client, so the adapter it binds is not protected.
Evidence: `evidence/R2_06_discovery_after_rr01_logcat.txt`.

### App A foreground client (11:06, genuine SDK 0.5.1-e32-lab)

```
TopwiseAdapterSession: start bind success=true state=CONNECTED err=null
AdapterConnector: HAL_HANDSHAKE pkg=com.dotroid.ee.adapter.topwise id=topwise-mp45p-lab model=MP45P fw=2.1.69
    initOk=true initCode=0 initMsg=adapter initialized (MP45P) cloudPos=true healthState=AVAILABLE isAvailable=true
AdapterConnector: REGISTER_RESULT id=topwise-mp45p-lab state=AVAILABLE reason=registered_and_available
EE_E2E: discoverAdapters category=PASS code=OK msg=success=true adapters=1
```

Evidence: `evidence/R2_probe_first_run.log`

| Check | Result |
|-------|--------|
| `discoverAdapters` | PASS: 1 adapter |
| Adapter authentication (both directions) | PASS |
| HAL handshake | PASS: `initOk=true initCode=0` |
| Hardware capabilities / health | MP45P, firmware 2.1.69, CloudPOS connected, `AVAILABLE` |
