# Phase 8B progress register

| Workstream | State | Notes |
|------------|-------|-------|
| 8B.1 Unified caller authentication | Implemented in source | `UnifiedCallerTrust`, `UnifiedCallerResolver`, both host services, entry-plane digest export |
| 8B.2 Durable payment journal | Implemented in source | `SqlitePaymentJournal` wired from `EeHostApplication`; in-memory journal kept for tests |
| 8B.3 Isolated LAB synthetic execution | Implemented, default off | Opt-in debug property; release forced false; `MOCK_PROCESSOR` only |
| 8B.4 Adapter discovery | Diagnostic only | Empty trust still yields zero adapters, now with `DISCOVERY_TRUST_CONFIG_MISSING`. `TEST_ONLY` checks not removed. Adapter pin set in `gradle.properties` |
| 8B.5 SDK completion | Implemented | `ConfigurationClient.resetConfiguration`; app version `0.5.1-e32-lab` / versionCode 2 |

## Gates

`PAYMENTS_DISABLED=true`, `CARD_PRESENT_ENABLED=false`, `PRODUCTION_QUALIFIED=false`. Not pushed.

## Tests run (JAVA_HOME Microsoft JDK 17.0.20)

`:ee-app:test` is an Android variant aggregator and rejects `--tests`. The same filters were applied to `testDebugUnitTest`:

`gradlew.bat :ee-payment-api:testDebugUnitTest :ee-payment-client:testDebugUnitTest :ee-app:testDebugUnitTest --tests "*Unified*" --tests "*PaymentOrchestrator*" --tests "*SqlitePayment*" --tests "*SensitiveData*"`

Result: BUILD SUCCESSFUL.

| Class | Tests | Failures |
|-------|------:|---------:|
| `UnifiedCallerTrustTest` | 5 | 0 |
| `UnifiedCallerResolverTest` | 5 | 0 |
| `PaymentOrchestratorTest` | 14 | 0 |
| `SqlitePaymentJournalTest` | 2 | 0 |
| `SensitiveDataGuardTest` | 8 | 0 |
| `SensitiveDataConfigurationResetContractTest` | 1 | 0 |

Also `:ee-adapter-spi:testDebugUnitTest --tests "*HalMutualAuth*"` passed, including `package|sha256` adapter parsing.

## Remaining gaps

- No device or HIL retest, and no new APK was installed.
- External App A submit still returns `PAYMENTS_DISABLED` until a debug build with `-Pdotroid.lab.synthetic.enabled=true`.
- The checked-in App A spec has no `CONFIG_WRITE`, so apply/reset return unauthorized for that caller.
- Release artifacts blank both LAB trust specs and force synthetic execution off.
- Stage A instrumentation that requires an empty adapter spec must pass `-Pdotroid.lab.adapter.trust=`.
- Payment SQLite is private and scrubbed, not the AES-GCM session journal.
- `discoverAdapters` is still empty until a trusted adapter is installed and the HAL handshake succeeds. `DISCOVERY_EMPTY_QUERY` covers the case where no adapter service is installed.
- `getServiceInfo` / `getCapabilities` stay callable without a matched caller so the closed gate is visible.
- Privileged cert rotation is one SHA-256 per package line; a second line for the same package fails closed.
