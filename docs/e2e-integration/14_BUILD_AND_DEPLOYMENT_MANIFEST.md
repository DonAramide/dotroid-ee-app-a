# 14 — Build and deployment manifest

**New integrated build:** none  
**App A source:** unchanged at `b9048bf6098cc36ffb1d18c916740d7a9a4a0e7b`  
**App B source:** not on this machine

## Packages copied for evidence

Copied from the device into `dist/e2e/`. `*.apk` is gitignored. Hashes are also in `dist/e2e/SHA256SUMS.txt`.

| File | SHA-256 | Signer SHA-256 |
| --- | --- | --- |
| `com.dotroid.ee.integrationlab-1.0.0-lab.apk` | `b19eedd4cd8b3c15634a4e30bc4632f5ed9935a20557f9197a939f132624ef5f` | `452446bf6ebd69f7a7a76d38efc35f004e94af415a911009addd0e59791907ff` |
| `com.dotroid.ee-0.5.0-e32.apk` | `1a2eafc1948af09dfcc37d916b2a242237574f0b6be19ef033fcf8bb3d4e13c2` | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| `com.dotroid.ee.adapter.topwise-0.4.0-phase3c3.apk` | `c012408191c95958daba762e770ecdf191d63a14ef07cee186f7f91e98396bea` | `7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d` |

No private key, keystore, or `lab-signing/` secret is in `dist/e2e/`.

## Installation

The MP45P already has these three packages. They were not reinstalled and not uninstalled. When a source-matched App B build exists, install it only with an owner-approved non-destructive update. Do not clear App B data as part of that update unless the owner approves the data loss separately.

App A lab and demo share `com.dotroid.ee.integrationlab` and replace each other. The untrusted test package is `com.dotroid.ee.integrationlab.untrusted` and is not installed.

## Trust provisioning

Do not add the observed App B fingerprint to `app/src/main/assets/lab_trust.json` until the owner approves that signer out of band. After approval, rebuild the lab flavor and install it over the existing lab package. App B must then be given App A's certificate through App B's own trust mechanism, with qualification privileges only.

## Reproduction of this baseline

1. One device: `adb devices -l` shows `HE8558H000567`.
2. `adb shell getprop ro.build.display.id` returns `Z3326AE_ETRANZACT_MP45P_TSEC_V2.0.5_user`.
3. `adb shell dumpsys package com.dotroid.ee` shows versionName `0.5.0-e32` and the three bind actions.
4. `adb shell cmd package resolve-activity --brief -a com.dotroid.ee.action.SETTINGS -p com.dotroid.ee` returns no activity. The same is true for `UPDATES`.
5. Confirm `C:\dev\dotroid-emv-engine` is still absent before any claim that the SDK resolved.

JDK used for `apksigner`: `C:\Program Files\Android\Android Studio1\jbr`. Build-tools `34.0.0`.

## Screenshots and Binder logs

No new screenshot. The device has no `screencap` binary. No Binder log of a successful transaction exists. Sanitized diagnostics from the earlier blocked client session are described in reports 07 and 09.
