# 02 — R2 Three-Plane Binder

Date: 2026-12-18
Test: `R2QualificationTest#t01_threePlaneBinder` (tag `EE_R2`)
APK: `app-lab-debug.apk` (App A, `com.dotroid.ee.integrationlab`, signer `da2fed50…`)
App B: `com.dotroid.ee` `0.5.1-e32-lab` (`8b059f0a…`)

| Check | Result | Value |
|-------|--------|-------|
| Connect all planes | PASS | `state=CONNECTED entry=true payment=true config=true` |
| Caller authentication | PASS | `auth=CERTIFICATE_MATCH trusted=true` |
| `IPaymentService.getServiceInfo` | PASS | `protocol=1001 package=com.dotroid.ee version=0.5.1-e32-lab` |
| `getProtocolVersion` / `negotiateProtocol` | PASS | `1001` / `selected=1001` |
| `getCapabilities` | PASS | `paymentsDisabled=true productionQualified=false processors=1` |
| `IEEManager.getServiceInfo` | PASS | `protocol=1`, service instance id reported |
| `getSupportedIpcCapabilities` | PASS | `count=5` |
| `getServiceHealth` | PASS | `serviceState=READY`, `adapterDiscoveryStatus=READY`, `adapterConnectionStatus=CONNECTED`, `journalHealthy=true` |

This closes r1 blocker B-04 (entry-plane authentication was rejected for App A under 0.5.0).

Result: **PASS** (first run and final regression run).

Evidence: `evidence/R2_t01_threePlaneBinder.log`, `evidence/regression/R2_t01_threePlaneBinder.log`
