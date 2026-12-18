# 04 — Topwise Adapter Discovery and Hardware Report

**Date:** 2026-12-17  
**Branch:** `feat/ee-phase8b-remediation`  
**Authorization:** `DOTROID_EE_PHASE8B_REMEDIATION_APPROVED`

## Root cause (B-06)

Prior App A session observed `discoverAdapters → success=true, adapters=0`.

Primary cause identified in App B host path:

1. `AdapterConnector.discoverAndBindAll()` discovers installed packages matching `com.dotroid.ee.adapter.action.BIND`.
2. Before bind, `HalTargetPackageVerifier` authenticates the adapter package against `LAB_TRUSTED_ADAPTER_SPEC` / signed adapter registry.
3. When adapter trust is **empty**, verification fails closed (`TRUST_CONFIG_MISSING` / equivalent). Adapters are refused and never registered as AVAILABLE.
4. `discoverAdapters` then returns the empty AVAILABLE list — still a successful Binder RPC.

This is **not** the same failure as payment caller auth. Entry Binder can succeed while adapter discovery remains empty.

## Remediation

`gradle.properties` now provisions:

```text
dotroid.lab.adapter.trust=com.dotroid.ee.adapter.topwise|7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d
```

Signer digest matches Phase 8A LAB adapter fingerprint report.  
`TEST_ONLY_ADAPTER` restrictions and channel policy (`DEVELOPMENT,LAB`) are preserved.

Discovery diagnostics distinguish:

| Condition | Disposition |
|-----------|-------------|
| Package absent | Package absent |
| Trust blank | `DISCOVERY_TRUST_CONFIG_MISSING` |
| Certificate rejected | Certificate rejected |
| Protocol incompatible | Protocol incompatible |
| Channel / TEST_ONLY rejected | Channel rejected |
| Ready | Discovered and ready |

## Hardware qualification status

| Check | Status |
|-------|--------|
| Adapter package expected | `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` |
| Trust pin provisioned in LAB build | YES |
| Device HIL detection this session | **NOT_RUN** (await device attach / owner HIL window) |
| `CARD_PRESENT_ENABLED` | remains `false` (global gate unchanged) |
| Live PIN / live financial auth | NOT AUTHORIZED / not implemented |

## Disposition

**B-06: REMEDIATED_AT_SOURCE — RUNTIME_HIL_PENDING**

Source and LAB trust config corrected. Physical `discoverAdapters>0` and test-card detection require a device run with the rebuilt APK and installed adapter; classified NOT_RUN until that evidence exists.
