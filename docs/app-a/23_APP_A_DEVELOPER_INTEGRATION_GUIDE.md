# 23 — App A developer integration guide

App A is the external client. App B remains the payment engine.

## What you may call

Only methods that appear in `PublicContractCatalog`, and only through a future typed SDK adapter. Do not add reflection. Do not copy AIDL into this repo to guess signatures.

When `ee-payment-api` and `ee-payment-client` are available:

1. Publish them to a local Maven repo or `app/libs`.
2. Depend on those coordinates from `core-ipc` only.
3. Replace the body of `LabIntegrationGateway.invoke`, `submit`, `queryStatus`, `cancel`, and `replay` with the SDK calls.
4. Set `SdkArtifacts.PRESENT` from the real artifact, not by hand, once the classes resolve.
5. Implement `IPaymentCallback` on a background handler and feed `EventSequenceTracker`.
6. Launch PAY only with the descriptor from `createPaymentLaunchDescriptor`.

Entry uses `ee-ipc-api` and `ee-ipc-client` the same way, in a separate path. Entry access must not be treated as payment submit.

## What you must not do

- Import App B implementation modules.
- Open App B's database.
- Log PIN, PAN, track, CVV, keys, or launch tokens. `Redactor` is an allowlist.
- Resubmit a financial request after a timeout, process death, or missed callback.
- Turn a demo response into an approved transaction. Demo never binds.
- Weaken `PAYMENTS_DISABLED`, `CARD_PRESENT_ENABLED`, or `PRODUCTION_QUALIFIED` on App B. This app has no switch client that could do that.

## Trust

`assets/lab_trust.json` starts empty. Empty rejects every certificate before bind. Add a pin only after out-of-band approval. Partner and untrusted release builds use different LAB keystores so a later test can prove that the package name alone is not enough.

## Amounts

Use `Money`. NGN uses exponent 2. Balance inquiry is zero minor units.

## QuickMic

`QuickMicBoundary.STATUS` is `NOT_AVAILABLE`. Leave it until App B publishes a contract. Do not add PIN cryptography here.
