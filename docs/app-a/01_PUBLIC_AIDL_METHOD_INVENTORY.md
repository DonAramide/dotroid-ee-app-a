# 01 — Public AIDL method inventory

**Machine-readable source:** `PublicContractCatalog` in `core-model`.  
**Evidence class:** directive expectation. Not read from AIDL.

Every row is `DOCUMENTED_NOT_IMPLEMENTED` except QuickMic, which is `NOT_APPLICABLE`.

Signatures are prefixed `EXPECTED_UNVERIFIED` in the app. They are not Binder transaction codes.

| Plane | Interface | Method | Expected privilege | Automated id |
| --- | --- | --- | --- | --- |
| Entry | IEEManager | getServiceInfo | ENTRY_ACCESS | AUTO-IEEManager-getServiceInfo |
| Entry | IEEManager | getProtocolVersion | ENTRY_ACCESS | AUTO-IEEManager-getProtocolVersion |
| Entry | IEEManager | getServiceInstanceId | ENTRY_ACCESS | AUTO-IEEManager-getServiceInstanceId |
| Entry | IEEManager | getSupportedIpcCapabilities | ENTRY_ACCESS | AUTO-IEEManager-getSupportedIpcCapabilities |
| Entry | IEEManager | getHealthService | ENTRY_ACCESS | AUTO-IEEManager-getHealthService |
| Entry | IEEManager | getServiceHealth | ENTRY_ACCESS | AUTO-IEEManager-getServiceHealth |
| Entry | IEEManager | negotiateProtocol | ENTRY_ACCESS | AUTO-IEEManager-negotiateProtocol |
| Entry | IEEManager | discoverAdapters | ENTRY_ACCESS | AUTO-IEEManager-discoverAdapters |
| Entry | IEEManager | getAdapterInfo | ENTRY_ACCESS | AUTO-IEEManager-getAdapterInfo |
| Entry | IEEManager | openEntrySession | ENTRY_ACCESS | AUTO-IEEManager-openEntrySession |
| Entry | IEEManager | querySession | ENTRY_ACCESS | AUTO-IEEManager-querySession |
| Entry | IEEManager | closeEntrySession | ENTRY_ACCESS | AUTO-IEEManager-closeEntrySession |
| Entry | IEEManager | registerClientCallback | ENTRY_ACCESS | AUTO-IEEManager-registerClientCallback |
| Entry | IEEManager | unregisterClientCallback | ENTRY_ACCESS | AUTO-IEEManager-unregisterClientCallback |
| Entry | IEEManager | resolveUnknownOutcome | ENTRY_ACCESS | AUTO-IEEManager-resolveUnknownOutcome |
| Entry | IEntrySession | startDetection | ENTRY_ACCESS | AUTO-IEntrySession-startDetection |
| Entry | IEntrySession | cancelDetection | ENTRY_ACCESS | AUTO-IEntrySession-cancelDetection |
| Entry | IEntrySession | readNonFinancialStatus | ENTRY_ACCESS | AUTO-IEntrySession-readNonFinancialStatus |
| Entry | IEntrySession | requestSafeCleanup | ENTRY_ACCESS | AUTO-IEntrySession-requestSafeCleanup |
| Entry | IEntrySession | releaseSession | ENTRY_ACCESS | AUTO-IEntrySession-releaseSession |
| Callback | IEntryCallback | onEntryEvent | CALLBACK | AUTO-IEntryCallback-onEntryEvent |
| Payment | IPaymentService | getServiceInfo | PAYMENT_STATUS_READ | AUTO-IPaymentService-getServiceInfo |
| Payment | IPaymentService | getProtocolVersion | PAYMENT_STATUS_READ | AUTO-IPaymentService-getProtocolVersion |
| Payment | IPaymentService | getCapabilities | PAYMENT_STATUS_READ | AUTO-IPaymentService-getCapabilities |
| Payment | IPaymentService | negotiateProtocol | PAYMENT_SUBMIT | AUTO-IPaymentService-negotiateProtocol |
| Payment | IPaymentService | submitTransaction | PAYMENT_SUBMIT | AUTO-IPaymentService-submitTransaction |
| Payment | IPaymentService | getTransactionStatus | PAYMENT_STATUS_READ | AUTO-IPaymentService-getTransactionStatus |
| Payment | IPaymentService | cancelTransaction | PAYMENT_SUBMIT | AUTO-IPaymentService-cancelTransaction |
| Payment | IPaymentService | registerTransactionListener | PAYMENT_EVENT_LISTEN | AUTO-IPaymentService-registerTransactionListener |
| Payment | IPaymentService | unregisterTransactionListener | PAYMENT_EVENT_LISTEN | AUTO-IPaymentService-unregisterTransactionListener |
| Payment | IPaymentService | replayEvents | PAYMENT_EVENT_LISTEN | AUTO-IPaymentService-replayEvents |
| Payment | IPaymentService | createPaymentLaunchDescriptor | PAYMENT_SUBMIT | AUTO-IPaymentService-createPaymentLaunchDescriptor |
| Callback | IPaymentCallback | onPaymentEvent | CALLBACK | AUTO-IPaymentCallback-onPaymentEvent |
| Configuration | IConfigurationService | getConfigurationSchema | CONFIG_READ | AUTO-IConfigurationService-getConfigurationSchema |
| Configuration | IConfigurationService | getEffectiveConfiguration | CONFIG_READ | AUTO-IConfigurationService-getEffectiveConfiguration |
| Configuration | IConfigurationService | validateConfiguration | CONFIG_READ | AUTO-IConfigurationService-validateConfiguration |
| Configuration | IConfigurationService | applyConfiguration | CONFIG_WRITE | AUTO-IConfigurationService-applyConfiguration |
| Configuration | IConfigurationService | resetConfiguration | CONFIG_WRITE | AUTO-IConfigurationService-resetConfiguration |
| Future | QuickMic | capabilityStatus | NONE | AUTO-QUICKMIC |

Positive, negative, and recovery ids are `POS-<interface>-<method>`, `NEG-<interface>-<method>`, and `REC-<interface>-<method>`. UI locations are Entry console, PAY, SETTINGS, or UPDATES.

`IEntryCallback.onEntryEvent` is a placeholder name. The real callback set is unknown.

Inventory count of directive methods: 38, plus 1 future item. Implemented methods discovered from App B: 0.
