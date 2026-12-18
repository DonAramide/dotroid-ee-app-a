# 22 — Settings qualification (resume)

**Date:** 2026-12-17  
**Device:** HE8558H000567  
**Status:** schema read and SETTINGS launch evidenced; apply, read-back, and reset not qualified  
**Production:** NOT_AUTHORIZED

Report 06 remains the blocked baseline (no configuration client, SETTINGS action unresolved). This report uses the same device session as report 21.

## Runtime results

| Operation | Result | Evidence |
| --- | --- | --- |
| Configuration plane bind | PASS | `configuration=true` |
| `getConfigurationSchema` | PASS | `category=PASS code=OK msg=schemaChars=965` |
| SETTINGS product UI | PASS for launch | `SETTINGS launched=true`. Message: engine-issued token. Token value not logged |
| `getEffectiveConfiguration` | NOT_RUN | Not in the probe |
| `validateConfiguration` | NOT_RUN | Not in the probe |
| `applyConfiguration` | NOT_RUN | Not in the probe. `CONFIG_WRITE` was not in the App A provisioning request |
| `resetConfiguration` | CLIENT_WRAPPER_GAP | AIDL method exists on `IConfigurationService`. `ConfigurationClient` 0.5.0-e32 does not expose a wrapper. The gateway returns `CLIENT_WRAPPER_GAP` and does not transact. The probe did not invoke it |
| Property inventory of the 965-character schema | NOT_RUN | The character count was logged. The schema body was not saved, so the 46 local keys were not checked against this response |
| Frozen configuration on the App B settings UI | NOT_RUN | Launch succeeded. No settings-surface inventory was captured |
| QuickMic | NOT_APPLICABLE | Home shows `QuickMic NOT_AVAILABLE`. No public QuickMic contract |

Home also showed `Gate  payment false`, which is the closed payment gate and not a configuration write.

## What the schema read establishes

App B returned a configuration schema document over the bound configuration plane. Length 965 is the entire saved fact about that document. Report 18's local catalog (`APP_B_CONFIGURATION_SCHEMA_v1_46`, 46 keys, 7 legacy keys `NOT_SUPPORTED`) stays the App A model. Equality between that catalog and this response was not recomputed from the device payload.

## Reset gap

`LabIntegrationGateway.invokeConfiguration` handles `resetConfiguration` as:

`ConfigurationClient 0.5.0-e32 does not expose resetConfiguration. AIDL exists on IConfigurationService.`

Category BLOCKED, error `CLIENT_WRAPPER_GAP`, `authoritative=false`. A successful reset is not claimed. Granting `CONFIG_WRITE` would still leave this wrapper gap in the shipped client.

## Verdict

| Claim | Verdict |
| --- | --- |
| Settings launch through `createProductUiLaunchDescriptor("SETTINGS")` | PASS |
| Schema read from App B | PASS (transport and length) |
| Authorized apply and read-back | NOT_RUN |
| Reset | CLIENT_WRAPPER_GAP |
| Full settings qualification | not complete |
| Production | NOT_AUTHORIZED |
