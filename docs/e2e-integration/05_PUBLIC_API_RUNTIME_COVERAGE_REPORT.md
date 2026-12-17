# 05 — Public API runtime coverage report

**Status:** NOT_RUN  
**Inventory source:** App A's directive catalog, not an SDK  
**Runtime invocations of App B:** none in this phase

`PublicContractCatalog` still lists the directive methods as `DOCUMENTED_NOT_IMPLEMENTED`. That catalog was not replaced, because there is no compiled public API to reconcile. An earlier explorer execution of `IEEManager.getServiceInfo` on the installed lab build recorded `BLOCKED · SDK_ARTIFACT_MISSING · UNAUTHORIZED`. That is a local diagnostic, not a remote method call.

| Class | Count | Meaning |
| --- | --- | --- |
| VERIFIED_PASS | 0 | No method was executed through a typed client |
| VERIFIED_FAIL | 0 | No method was executed |
| NOT_SUPPORTED | 0 | Cannot be decided without the real contract |
| CONTRACT_MISMATCH | 0 | No AIDL diff |
| BLOCKED | 38 directive methods plus QuickMic | SDK and trust are absent. QuickMic stays `NOT_APPLICABLE` / future integration |
| NOT_RUN | all runtime positive, negative, and callback tests | Stopped at the SDK blocker |

Callback interfaces were not fed by hand. No state-changing payment or configuration method was sent.

Coverage file: `dist/e2e/PUBLIC_API_COVERAGE.json`.
