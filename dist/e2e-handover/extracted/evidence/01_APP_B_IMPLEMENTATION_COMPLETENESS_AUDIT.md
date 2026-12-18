# 01 — App B Implementation Completeness Audit

**Source:** `C:\dev\dotroid-emv-engine` @ `feat/ee-payment-engine` / `537c6b3` (+ handover remediations)  
**Protocol (payment):** `DOTROID_PAYMENT_IPC` **v1.1** (`PROTOCOL_VERSION=1001`)  
**Protocol (entry):** `EeIpcContract.PROTOCOL_VERSION=1`

## Entry plane — COMPLETE

| Item | Status | Evidence |
|------|--------|----------|
| IEEManager | EXISTS | `ee-ipc-api/.../IEEManager.aidl` |
| IEntrySession | EXISTS | session lifecycle + detection + safe cleanup |
| Entry callbacks | EXISTS | `IEntryCallback` |
| Adapter discovery | EXISTS | `discoverAdapters` / `getAdapterInfo` |
| Hardware capability discovery | EXISTS | adapter metadata + session technologies |
| Session lifecycle | EXISTS | open / query / close / release |
| Hardware detection | EXISTS | `startDetection` / `cancelDetection` |
| Safe cleanup | EXISTS | `requestSafeCleanup` |
| Bind action | EXISTS | `com.dotroid.ee.action.BIND_EE_SERVICE` |
| Caller auth | EXISTS | `CallerAuthenticator` in `EeHostService` |

## Payment plane — COMPLETE

| Item | Status | Evidence |
|------|--------|----------|
| IPaymentService | EXISTS | full AIDL surface |
| IPaymentCallback | EXISTS | oneway `onPaymentEvent` |
| PaymentTransactionRequest | EXISTS | Parcelable |
| PaymentSubmitResult | EXISTS | Parcelable |
| PaymentTransactionResult | **N/A as named type** | Use `PaymentStatusSnapshot` + `PaymentEvent` |
| PaymentEvent / StatusSnapshot / LaunchDescriptor | EXISTS | |
| Event replay | EXISTS | `replayEvents` |
| Idempotency | EXISTS | fingerprint + DUPLICATE/CONFLICT |
| Durable journal | EXISTS | `PaymentJournal` / recovery coordinator |
| UNKNOWN_OUTCOME recovery | EXISTS | status + enquiryRequired |
| SAFE_ONLY routing | EXISTS | `SafeOnlyProcessorRouter` |
| Bind action | EXISTS | `com.dotroid.ee.action.BIND_PAYMENT_SERVICE` |

## Configuration plane — COMPLETE

| Item | Status | Evidence |
|------|--------|----------|
| IConfigurationService | EXISTS | schema/effective/validate/apply/reset |
| Schema | EXISTS | PaymentUiConfiguration v1 (46 keys) |
| Validation / apply / reset | EXISTS | OCC version conflict supported |
| Precedence | EXISTS | Mandatory→…→BuiltIn |
| Snapshot isolation | EXISTS | freeze on ACCEPTED |
| Bind action | EXISTS | `com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE` |

## Product UI — COMPLETE (with LAB launch remediation)

| Surface | Status |
|---------|--------|
| HOME | EXISTS (launcher) |
| SETTINGS + Integration Console | EXISTS; token-gated external action |
| PAY | EXISTS; token-gated |
| UPDATES | EXISTS; token-gated; caller-scoped externally |

## Security — COMPLETE (LAB caveats)

| Item | Status |
|------|--------|
| Caller authentication | EXISTS (runtime UID/package/cert) |
| Mutual certificate verification | EXISTS (pins / signed trust) |
| Scoped privileges | EXISTS |
| Durable application identity | EXISTS |
| Single-use launch authorization | EXISTS |
| Hardware resource arbitration | EXISTS |
| Sensitive-data redaction | EXISTS (`SensitiveDataGuard`) |
| Production gate enforcement | EXISTS (`PAYMENTS_DISABLED=true`, etc.) |

## LAB caveats

- PaymentHostService LAB caller resolution still uses UID placeholder privileges when signed trust not injected — suitable for LAB only (`PASS_WITH_LAB_TRUST_CAVEAT`).
- External financial submit remains blocked by `PAYMENTS_DISABLED`.

## Overall

**IMPLEMENTATION_COMPLETE_FOR_PUBLIC_SDK_HANDOVER** (protocol unchanged at v1.1; additive `createProductUiLaunchDescriptor` for SETTINGS/UPDATES).
