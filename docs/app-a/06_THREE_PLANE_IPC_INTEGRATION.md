# 06 — Three-plane IPC integration

`LabIntegrationGateway` binds three actions independently:

1. Entry — `com.dotroid.ee.action.BIND_EE_SERVICE`
2. Payment — `com.dotroid.ee.action.BIND_PAYMENT_SERVICE`
3. Configuration — `com.dotroid.ee.action.BIND_CONFIGURATION_SERVICE`

Each intent is limited with `setPackage("com.dotroid.ee")`. The manifest `<queries>` block declares the package and those actions so Android 11+ package visibility can see them.

Binder work runs on `Dispatchers.IO`. `interfaceDescriptor` and `linkToDeath` are not called on the main thread. `ServiceConnection` callbacks only hand the `IBinder` to the waiting coroutine.

A client timeout becomes `CLIENT_TIMEOUT_NOT_AUTHORITATIVE` and does not prove the remote side failed to run. Binder death moves the snapshot to `DISCONNECTED` and does not create a payment.

`CONNECTED` is produced only by `ConnectionDecider` when the package is installed, the signer matches an approved pin, all three planes are up, the SDK is present, and protocol negotiation succeeded. With the SDK absent, a real bind can be at most `PARTIALLY_CONNECTED`.

Typed methods are not invoked. The allowlist is `PublicContractCatalog`. There is no reflection over Binder transaction codes.

`DemoIntegrationGateway` does not bind. Its copy says `DEMO SIMULATION`.
