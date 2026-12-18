# 18 — Configuration schema reconciliation (Phase A3)

**Date:** 2026-12-17  
**Phase:** A3  
**Status:** COMPLETE as a local schema reconciliation  
**Runtime schema read:** NOT_RUN  
**Production:** NOT_AUTHORIZED

`ConfigurationCatalog.SOURCE` is `APP_B_CONFIGURATION_SCHEMA_v1_46`. The authoritative set is 46 keys. Seven legacy App A keys are explicitly `NOT_SUPPORTED` and are not in the authoritative list.

`getConfigurationSchema` was not called on the device. Report 06 remains the blocked settings baseline. Local catalog equality is not a remote schema PASS.

## Source

| Item | Value |
| --- | --- |
| Catalog | `core-model/.../ConfigurationCatalog.kt` |
| `SOURCE` | `APP_B_CONFIGURATION_SCHEMA_v1_46` |
| Authoritative keys | 46 |
| Legacy App A keys | 7, each `status=NOT_SUPPORTED` |
| Unit check | `:core-model:testDebugUnitTest` PASSED (`assertEquals(46, …)`, source string, 7 unsupported, `logoUri` and `amountTextColor` absent from authoritative keys) |
| Settings UI | Draft editors follow these keys. Apply and validate are wired to `ConfigurationClient`. They have not been run against App B. |

## Authoritative keys (46)

| Group | Keys |
| --- | --- |
| Branding (4) | `backgroundColor`, `primaryColor`, `secondaryColor`, `textColor` |
| Amount (6) | `showAmount`, `showCurrency`, `showAmountBeforeCardAccepted`, `showAmountAfterCardAccepted`, `showAmountAfterAuthorization`, `amountTextSize` |
| Transaction (3) | `showTransactionType`, `showProcessorName`, `showCardholderName` |
| Card (12) | `showCardImage`, `showCardScheme`, `showMaskedCardNumber`, `showInsertCardImage`, `showInsertCardText`, `insertCardText`, `tapCardText`, `swipeCardText`, `showCardAcceptedText`, `cardAcceptedText`, `showRemoveCardText`, `removeCardText` |
| Processing (9) | `showProcessingText`, `processingText`, `showProcessingAnimation`, `maskTransactionText`, `maskedTransactionText`, `showCountdown`, `countdownSeconds`, `showCountdownAfterCardAccepted`, `showCancelButton` |
| Result (11) | `showResultScreen`, `successText`, `failureText`, `showSuccessImage`, `showFailureImage`, `showResponseCode`, `showTransactionReference`, `autoReturnToCaller`, `returnToCallerOnSuccess`, `returnToCallerOnFailure`, `resultDisplayDurationSeconds` |
| Policy (1) | `allowManualPay` |

Mandatory disclosure flags in the local catalog: `showAmount`, `showCurrency`, `showResultScreen`, `showResponseCode`.

## Legacy App A keys — not in the App B schema

| Key | Status |
| --- | --- |
| `logoUri` | NOT_SUPPORTED |
| `amountTextColor` | NOT_SUPPORTED |
| `insertCardImageUri` | NOT_SUPPORTED |
| `successImageUri` | NOT_SUPPORTED |
| `failureImageUri` | NOT_SUPPORTED |
| `showTransactionProcessingImage` | NOT_SUPPORTED |
| `transactionProcessingImageUri` | NOT_SUPPORTED |

`ConfigurationValidator` rejects unknown keys. Those seven names must not be sent as if they were App B schema.

## Privileges versus the default trust request

Authoritative properties are modelled with privilege `CONFIG_WRITE` for mutation. The default App B caller request in `APP_B_LAB_TRUST_PROVISIONING_REQUEST.md` grants read and validate only:

| Operation | Privilege | In default request |
| --- | --- | --- |
| Read schema | `CONFIG_SCHEMA_READ` | yes |
| Read effective configuration | `CONFIG_READ` | yes |
| Validate a document | `CONFIG_VALIDATE` | yes |
| Apply or reset | `CONFIG_WRITE` | no |

`applyConfiguration` and `resetConfiguration` stay unauthorized until a separate owner approval. This report does not grant that privilege.

## Verdict

| Claim | Verdict |
| --- | --- |
| Local catalog replaced with App B schema v1 (46) | COMPLETE |
| Seven legacy keys marked NOT_SUPPORTED | COMPLETE |
| Remote `getConfigurationSchema` | NOT_RUN |
| Remote validate or apply | NOT_RUN |
| `CONFIG_WRITE` granted on App B | not requested |
