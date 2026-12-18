# 07 — Topwise Adapter Compatibility Report

## Target

| Field | Value |
|-------|-------|
| Package | `com.dotroid.ee.adapter.topwise` |
| Version name | `0.4.0-phase3c3` |
| Module | `ee-adapter-topwise` |
| minSdk | 26 (API 27 MP45P compatible) |
| Bind action | `com.dotroid.ee.adapter.action.BIND` |
| EE target package | `com.dotroid.ee` |
| Channel policy | `DEVELOPMENT,LAB` |
| `TEST_ONLY_ADAPTER` | `true` |

## Compatibility with authoritative App B

| Check | Disposition |
|-------|-------------|
| Adapter IPC / discovery | App B queries `com.dotroid.ee.adapter.action.BIND` and package `com.dotroid.ee.adapter.topwise` |
| Service bind contract | HAL adapter bind; EE entry plane discovers via `discoverAdapters` |
| Signer trust | LAB digests / signed adapter registry; device adapter cert SHA-256 `7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d` |
| Hardware capability discovery | Supported via entry plane adapter metadata |
| API 27 | Yes (minSdk 26, armeabi-v7a) |
| Session ownership / exclusive arbitration | EE host HardwareResourceArbiter + entry session ownership |
| Safe cleanup | `IEntrySession.requestSafeCleanup` / `releaseSession` |
| Non-financial card detection | Entry detection path only |
| Certified EMV kernel | **Not modified** |
| Customer PIN / QuickMic | **Not enabled / not introduced** |

## Handover disposition

**COMPATIBLE_WITH_INSTALLED_0.4.0-phase3c3** — no automatic adapter replacement in this bundle.

If a newer adapter APK is later required, export separately with owner authorization. Do not uninstall the installed adapter without owner decision.
