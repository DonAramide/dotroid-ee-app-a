# 03 — R2 SETTINGS and Configuration Plane

Date: 2026-12-18
Tests: `t02_configurationPlane`, SETTINGS part of `t04_payLaunchAndTokenReplay`

## Configuration plane (`IConfigurationService`)

| Call | Result | Value |
|------|--------|-------|
| `getConfigurationSchema` | PASS | `schemaChars=965` |
| `getEffectiveConfiguration` | PASS | `scope=ADMIN_DEFAULTS` |
| `validateConfiguration` | PASS | `valid=true` |
| `applyConfiguration` | Correctly refused | `UNAUTHORIZED applied=false version=1` |
| `resetConfiguration` (new in 0.5.1) | Correctly refused | `REJECTED UNAUTHORIZED applied=false version=1` |

App A does not hold `CONFIG_WRITE` and it was not granted. Refusal of both write calls is the
expected result. `resetConfiguration` is now wired through the genuine SDK call
(`configuration.resetConfiguration(scope, reason, expected)`); r1 reported it as unavailable.

## SETTINGS activity (token-gated)

| Step | Result |
|------|--------|
| Launch with a fresh one-shot token from `createLaunchDescriptor` | SETTINGS shown (`shown=true`) |
| Relaunch with the same token | Refused, activity finished (`shown=false`) |

No token values are logged; tests record only `tokenPresent` and `expiresInMs`.

Result: **PASS**.

Evidence: `evidence/R2_t02_configurationPlane.log`, `evidence/R2_t04_payLaunchAndTokenReplay.log`, `evidence/regression/`
