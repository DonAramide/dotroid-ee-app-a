# 19 — Device and APK compatibility (Phase A4)

**Date:** 2026-12-17  
**Phase:** A4  
**Status:** EVIDENCE_RECORDED  
**On-device install of this resume:** NOT_CONFIRMED  
**Authenticated Binder:** NOT_RUN  
**Production:** NOT_AUTHORIZED

Device facts below were measured earlier this session on the single attached terminal. The device then went offline during an install attempt. Package replacement and Binder sessions are not confirmed.

## Device

| Property | Value |
| --- | --- |
| Serial | HE8558H000567 |
| Manufacturer / model | Topwise MP45P |
| Android | 8.1.0 / API 27 |
| Firmware `ro.build.display.id` | `Z3326AE_ETRANZACT_MP45P_TSEC_V2.0.5_user` |
| Session transport | Went offline during the install attempt. Reconnect required before any further install or bind. |

The preserved baseline in report 00 is the same serial, Android release, API level, and firmware display id.

## Installed App B before any update

| Item | Value |
| --- | --- |
| Package | `com.dotroid.ee` |
| versionName / versionCode | `0.5.0-e32` / 1 |
| Signer SHA-256 | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| Signer vs handover | MATCH |
| Installed file SHA-256 | `1a2eafc1948af09dfcc37d916b2a242237574f0b6be19ef033fcf8bb3d4e13c2` |
| Handover APK SHA-256 | `7443cdadfdb4124f065d8150d3d2643baeaf9a0f4ea5f20e321087357ffa5d91` |
| Byte comparison | DIFFERENT bytes, same signer and version |
| In-place update | SAFE. Android can replace this package without a signer conflict. |
| Update applied this session | NOT_CONFIRMED |

APK provenance: `RELEASE_MANIFEST.json` records baseline commit `537c6b3` (`537c6b39df8c5f86dc0b4317984cd758f8f11d57`) from a dirty tree at packaging. The handover source tip is `2c80699` on `feat/ee-payment-engine`. The packaged APK digest is `7443cdadfdb4124f065d8150d3d2643baeaf9a0f4ea5f20e321087357ffa5d91`. The installed file digest `1a2eafc1…` is the pre-update device copy, not the handover APK.

## Adapter — do not replace

| Item | Value |
| --- | --- |
| Package | `com.dotroid.ee.adapter.topwise` |
| Version | `0.4.0-phase3c3` |
| Disposition | Present. Do not replace. Handover classifies it compatible and not part of this update. |

## Bind actions observed to resolve

Resolution is package-manager evidence. It is not an authenticated `bindService` result.

| Action | Component |
| --- | --- |
| `com.dotroid.ee.action.BIND_EE_SERVICE` | `EeHostService` |
| `com.dotroid.ee.action.BIND_PAYMENT_SERVICE` | `PaymentHostService` |
| `com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE` | `ConfigurationHostService` |

## App A lab APK built this resume

| Item | Value |
| --- | --- |
| Path | `app/build/outputs/apk/lab/debug/app-lab-debug.apk` |
| Package | `com.dotroid.ee.integrationlab` |
| SHA-256 | `28c1fbabe1bc7e82727edad1e0cf1190818fd6b91ae1a1a5060041c018d077d6` |
| Signer SHA-256 (`apksigner`) | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| Signer note | Same Android Debug key as App B on this machine |
| Install | NOT_CONFIRMED. The device went offline during the install attempt. The previous on-device App A signer in report 03 was `452446bf6ebd69f7a7a76d38efc35f004e94af415a911009addd0e59791907ff`. That digest still describes the last confirmed install, not this APK. |

`minSdk` 26 is below API 27, so the API level does not block installation. That does not confirm the install.

## Compatibility verdict

| Check | Verdict |
| --- | --- |
| Device identity | MATCH to HE8558H000567 / MP45P / API 27 / firmware `Z3326AE_ETRANZACT_MP45P_TSEC_V2.0.5_user` |
| App B signer vs handover | MATCH |
| App B bytes vs handover | DIFFERENT; in-place update SAFE; replacement NOT_CONFIRMED |
| Adapter | KEEP `0.4.0-phase3c3` |
| Service resolution | EeHostService, PaymentHostService, ConfigurationHostService |
| App A lab APK built | YES, digest `28c1fbab…` |
| App A lab APK installed | NOT_CONFIRMED |
| Binder after install | NOT_RUN / BLOCKED pending reconnect, install confirmation, and mutual trust |
