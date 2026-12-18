# 04_PUBLIC_CONTRACT_COMPATIBILITY_REPORT

See contracts/PUBLIC_API_INVENTORY.json and contracts/CONFIGURATION_SCHEMA.json.

- Payment protocol: DOTROID_PAYMENT_IPC v1.1 (1001)
- Entry protocol: EeIpcContract v1
- PaymentUiConfiguration keys: 46 authoritative
- App A repo missing on host — full 38-method / 52-property diff deferred to App A agent using the inventory files
- Additive API: IPaymentService.createProductUiLaunchDescriptor(String surface)
