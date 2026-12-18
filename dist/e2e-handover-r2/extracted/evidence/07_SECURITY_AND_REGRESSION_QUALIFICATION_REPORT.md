# 07 — Security and Regression Qualification Report

## Executed (this session / Phase 8B commit)

| Suite | Result |
|-------|--------|
| `UnifiedCallerTrustTest` (5) | PASS |
| `UnifiedCallerResolverTest` (5) | PASS |
| `PaymentOrchestratorTest` (14) | PASS |
| `SqlitePaymentJournalTest` (2) | PASS |
| `SensitiveDataGuardTest` (8) | PASS |
| `SensitiveDataConfigurationResetContractTest` (1) | PASS |
| `HalMutualAuth*` (adapter-spi) | PASS |

## Coverage mapped to directive intents

| Intent | Evidence |
|--------|----------|
| Unified trust parsing | UnifiedCallerTrustTest |
| Malformed / untrusted rejection | UnifiedCallerTrustTest |
| LAB synthetic isolation | PaymentOrchestratorTest (enabled ACCEPTED / disabled PAYMENTS_DISABLED) |
| Durable journal restart semantics | SqlitePaymentJournalTest (new instance, same DB file) |
| Sensitive metadata | SensitiveDataGuardTest |
| CONFIG_WRITE denial path | Host privilege check + App A trust omits CONFIG_WRITE |

## NOT_RUN this session (device / multi-APK)

- Same-signer unauthorized package on physical device  
- Separately signed unauthorized package on device  
- Forwarded Binder handle attack on device  
- Adapter trust rejection HIL  
- Physical test-card detection  
- Full `:ee-app:testDebugUnitTest` unfiltered suite beyond filtered classes  

These remain **NOT_RUN**, not PASS.
