# 00 — E2E repository and device baseline

**Date:** 2026-12-17  
**Authorization:** APP_A_APP_B_E2E_INTEGRATION_AND_CONTROLLED_LAB_QUALIFICATION_APPROVED  
**Device:** one attached device, Topwise MP45P, serial HE8558H000567

## App A

| Item | Value |
| --- | --- |
| Path | `C:\dev\dotroid-ee-app-a` |
| Branch | `master` |
| HEAD | `b9048bf6098cc36ffb1d18c916740d7a9a4a0e7b` |
| Subject | Add the Dotroid EE Integration Lab client. |
| Remote | none |
| Working tree at inspection | clean |
| Package | `com.dotroid.ee.integrationlab` |
| Source versionName | `1.0.0` with flavor suffix |
| Installed build | `1.0.0-lab`, versionCode 1, minSdk 26, targetSdk 35, debuggable |
| Installed path | `/data/app/com.dotroid.ee.integrationlab-CLoSULjeY988GFxpC9PXrQ==/base.apk` |
| Installed signer | `C=US, O=Android, CN=Android Debug` |
| Signer SHA-256 | `452446bf6ebd69f7a7a76d38efc35f004e94af415a911009addd0e59791907ff` |
| APK SHA-256 | `b19eedd4cd8b3c15634a4e30bc4632f5ed9935a20557f9197a939f132624ef5f` |
| LAB trust file | `app/src/main/assets/lab_trust.json` contains `approvedCertificateSha256: []` |

Partner and untrusted App A packages are not installed. No App A source file was modified during this baseline.

## App B source

| Location | Result |
| --- | --- |
| `C:\dev\dotroid-emv-engine` | Directory does not exist |
| `C:\dev` project roots | No other directory contains the App B package |
| `E:\DPS test App`, `E:\iips`, `E:\NewPOS`, `E:\Telpo`, `E:\horizon K11`, `C:\Users\IIPS\Android Project` | No `package="com.dotroid.ee"` |
| `E:\anl`, `E:\PDS-Preservation`, `E:\OutGoingAPK` | No EE engine repository |
| Gradle module cache and `~\.m2\repository` | No `ee-payment-*` or `ee-ipc-*` artifacts. Local Maven has `com/iips` only |
| App A tree | No `.aar` or `.aidl` |

Telpo EMV, NewPOS EMV, and the DPS test apps were left untouched. They are not a substitute for `com.dotroid.ee`.

**Hard integration blocker:** authoritative App B source and the four public SDK artifacts are unavailable on this machine. Typed Binder integration was not started.

## Installed App B

| Item | Value |
| --- | --- |
| Package | `com.dotroid.ee` |
| versionName | `0.5.0-e32` |
| versionCode | 1 |
| minSdk / targetSdk | 26 / 34 |
| Flags | debuggable, has code, allow clear user data |
| apkSigningVersion | 2 |
| Path | `/data/app/com.dotroid.ee-afNComWACSiG96bURessTg==/base.apk` |
| Installed | 2026-12-17 11:22:46 |
| Signer | `C=US, O=Android, CN=Android Debug` |
| Signer SHA-256 | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| APK SHA-256 | `1a2eafc1948af09dfcc37d916b2a242237574f0b6be19ef033fcf8bb3d4e13c2` |

The App B debug certificate is not the same certificate as the installed App A debug certificate. It was observed and was not added to `lab_trust.json`.

Declared and resolvable components:

| Action | Component |
| --- | --- |
| `android.intent.action.MAIN` / LAUNCHER | `com.dotroid.ee/.app.ui.HomeActivity` |
| `com.dotroid.ee.action.PAY` | `com.dotroid.ee/.app.ui.PayActivity` |
| `com.dotroid.ee.action.BIND_EE_SERVICE` | `com.dotroid.ee/.app.EeHostService` |
| `com.dotroid.ee.action.BIND_PAYMENT_SERVICE` | `com.dotroid.ee/.app.payment.PaymentHostService` |
| `com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE` | `com.dotroid.ee/.app.config.ConfigurationHostService` |

`com.dotroid.ee.action.SETTINGS` and `com.dotroid.ee.action.UPDATES` do not resolve to an activity. The package dump lists no requested permissions. Method signatures, protocol negotiation, and service implementation are not visible from the manifest.

## Related installed packages

| Package | versionName | Role |
| --- | --- | --- |
| `com.dotroid.ee.adapter.topwise` | `0.4.0-phase3c3` | Vendor adapter. Signer DN `CN=Dotoid, OU=Enterprise, O=Dotoid, L=Lagos, ST=Lagos, C=NG`. SHA-256 `7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d`. Bind service `com.dotroid.ee.adapter.topwise/.TopwiseAdapterBindService`. Holds Topwise CLOUDPOS card, EMV, and device permissions. |
| `com.iips.dotroid` | `1.0.2-staging` | Launcher / device-policy package. Not App B. Not modified. |

Adapter APK SHA-256: `c012408191c95958daba762e770ecdf191d63a14ef07cee186f7f91e98396bea`.

## Device

| Property | Value |
| --- | --- |
| `ro.product.manufacturer` | Topwise |
| `ro.product.brand` | alps |
| `ro.product.model` / device / name | MP45P |
| `ro.product.board` | MP45P |
| `ro.boot.hardware` / `ro.hardware` | mt6739 |
| `ro.build.version.release` | 8.1.0 |
| `ro.build.version.sdk` | 27 |
| `ro.build.version.security_patch` | 2019-08-05 |
| `ro.build.display.id` | `Z3326AE_ETRANZACT_MP45P_TSEC_V2.0.5_user` |
| `ro.build.fingerprint` | `alps/full_tb8765ap1_bsp_1g/tb8765ap1_bsp_1g:8.1.0/O11019/1754908143:user/test-keys` |
| `ro.serialno` | HE8558H000567 |
| ADB | `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`, one transport |

The fingerprint ends in `test-keys`. This is a user firmware image, not a production Google-signed system image. No second device was attached, so no device selection was required.

`adb shell pm path` and `dumpsys package` were read-only. No application database was read. No package was uninstalled.

## Protocol versions

App A expects `DOTROID_PAYMENT_IPC v1.1` and `DOTROID_ENTRY_IPC`. The installed App B package does not expose a protocol version in its manifest. Protocol negotiation was not run, because App A has no approved App B pin and no typed SDK.

## Classification of this baseline

App A provenance is established at `b9048bf`. App B provenance is the installed `0.5.0-e32` APK only. Source commit, SDK version, and AIDL compatibility are unknown.
