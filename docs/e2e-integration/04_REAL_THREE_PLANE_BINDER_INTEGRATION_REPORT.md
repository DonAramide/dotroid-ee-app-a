# 04 — Real three-plane Binder integration report

**Status:** NOT IMPLEMENTED  
**Connection displayed on device:** UNAUTHORIZED  
**Planes:** entry false, payment false, configuration false

`LabIntegrationGateway` was left on the fail-closed path. `submit`, `queryStatus`, `cancel`, `replay`, and `invoke` call `blocked(...)`, which records a diagnostic and returns `SDK_ARTIFACT_MISSING`. That method does not call `bindService` and does not transact.

The installed manifest does name the three host services and their bind actions. Those names match the constants already in `AppBIdentity`. Matching action strings are not a typed client. Without the public SDK:

- interface descriptors cannot be verified against a compiled Stub
- protocol negotiation cannot be called
- callbacks cannot be registered as real AIDL
- `SdkArtifacts.PRESENT` must stay `false`

No reflection and no raw transaction codes were added. CONNECTED was not displayed. The previous device session already showed this state, and this phase did not change it.

| Plane | Bind action in installed manifest | Typed client | Bound in this phase |
| --- | --- | --- | --- |
| Entry | `BIND_EE_SERVICE` → `EeHostService` | missing | no |
| Payment | `BIND_PAYMENT_SERVICE` → `PaymentHostService` | missing | no |
| Configuration | `BIND_CONFIGURATION_SERVICE` → `ConfigurationHostService` | missing | no |

Reconnection, death recipients, and the eight-second client timeout remain in the existing gateway for a future SDK build. They were not exercised against App B.
