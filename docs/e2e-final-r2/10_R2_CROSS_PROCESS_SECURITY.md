# 10 — R2 Cross-Process Security

Date: 2026-12-18
Tests: `t05_scopeAndSafetyRejections` (trusted App A), `t08_untrustedCallerRejected` (untrusted twin
`com.dotroid.ee.integrationlab.untrusted`, same debug signer, not in App B's trust list).

## Trusted caller out of scope (t05)

| Case | Result |
|------|--------|
| Foreign merchant | `REJECTED`, `PAYMENTS_DISABLED` (`APP_B_EXTERNAL_LAB_EXECUTION_REQUIRED`) |
| Foreign terminal | `REJECTED`, `PAYMENTS_DISABLED` |
| Live processor requested | `REJECTED`, `PAYMENTS_DISABLED` |
| Zero amount | `REJECTED`, `INVALID_REQUEST amount_must_be_positive` |

## Untrusted caller (t08)

| Check | Result |
|-------|--------|
| Entry-plane auth | `ENTRY_AUTH_REJECTED` (`state=UNAUTHORIZED`) |
| `submitTransaction` | `UNAUTHORIZED caller_not_matched` |
| SETTINGS launch | Not launched |
| Status read of App A's request | Empty / `NOT_SUBMITTED` (no cross-caller disclosure) |
| App B log | `caller_rejected:untrusted_package_forbidden` |

The untrusted package was never added to any trust list. No wildcard trust, adapter trust bypass or
`CONFIG_WRITE` grant was used.

## Token handling

Replayed and forged PAY tokens are denied; a replayed SETTINGS token is refused (`04`, `03`).

## Gaps

- Untrusted config-plane reads (`getConfigurationSchema`, `getEffectiveConfiguration`) were not
  exercised; the payment and config planes bind, and only the calls tested above were rejected.

Result: **PASS** (with the config-read gap noted).
