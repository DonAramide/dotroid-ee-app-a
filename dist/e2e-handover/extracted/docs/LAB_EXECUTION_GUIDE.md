# 06 — Isolated LAB Execution Profile

## Gates (held)

| Gate | Value | Enforcement |
|------|-------|-------------|
| `PAYMENTS_DISABLED` | `true` | BuildConfig + `EeHostApplication` `check(...)` |
| `CARD_PRESENT_ENABLED` | `false` | BuildConfig + check |
| `PRODUCTION_QUALIFIED` | `false` | BuildConfig + check |
| Release channel | `LAB` | BuildConfig `EE_RELEASE_CHANNEL` |

Normal App A submits while gated return `PaymentErrorCodes.PAYMENTS_DISABLED` (2004). Synthetic processor path exists behind the gate for host-side qualification suites; it must not be confused with production execution.

## Processor isolation

| Endpoint family | Status in this tree |
|-----------------|---------------------|
| NIBSS | Not wired as live adapter |
| Interswitch | Not wired as live adapter |
| Kimono | Not wired as live adapter |
| RexConnect | Not wired as live adapter |
| Mock / synthetic | `ee-processor-mock` / `MockPaymentProcessor` — synthetic only |

Routing policy: **SAFE_ONLY** (`SafeOnlyProcessorRouter`) — no uncertain secondary live submit.

## Required LAB scenarios (engine support)

| Scenario | Mechanism |
|----------|-----------|
| Synthetic approval / decline | Mock processor outcomes (host tests; gated for external submit) |
| Cancellation | `cancelTransaction` |
| Timeout | Request `timeoutMs` + orchestrator timeout handling |
| Unknown outcome | `PaymentStatuses.UNKNOWN_OUTCOME` + enquiry-required flags |
| Duplicate request | Idempotency key + `SubmitResultCodes.DUPLICATE` |
| Conflicting duplicate | `SubmitResultCodes.CONFLICT` |
| Safe recovery | `PaymentRecoveryCoordinator` + durable journal hydrate |
| Event replay | `replayEvents` |
| Hardware contention | `HARDWARE_BUSY` (2009) / entry plane arbiter |

## App A ↔ App B Binder

Genuine cross-process Binder is the supported LAB path (three exported services). Compilation of the public SDK alone is **not** runtime qualification.

## Production credentials

Not required. Must not be injected for LAB. Production processor networking remains disabled by gates.
