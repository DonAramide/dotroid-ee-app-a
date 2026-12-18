# Service Binding Guide

| Plane | Action | Package |
|-------|--------|---------|
| Entry | com.dotroid.ee.action.BIND_EE_SERVICE | com.dotroid.ee |
| Payment | com.dotroid.ee.action.BIND_PAYMENT_SERVICE | com.dotroid.ee |
| Configuration | com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE | com.dotroid.ee |

Use typed clients (`PaymentClient`, `ConfigurationClient`, `EeIpcClient`). Always negotiate protocol. Re-auth happens per Binder transaction on the host.
