# LAB installation guide

1. Install App B (`com.dotroid.ee`) only if that build is the one the lab is allowed to call. This tree does not include App B.
2. Install one App A variant:
   - `labDebug` for the primary qualification client
   - `partnerDebug` beside it when you need a second authorized-looking identity
   - `untrustedDebug` beside it for a signer that must be rejected
   - `demoDebug` only for UI walkthroughs. It replaces `labDebug` because they share an application id.
3. Open the app. The home state should be `DISCONNECTED` or, after Connect without a pin, `NOT_INSTALLED` or `UNAUTHORIZED`. It must not say `CONNECTED` just because the package name matches.
4. If App B is installed, copy the observed certificate only after out-of-band approval into `app/src/main/assets/lab_trust.json`, then rebuild.
5. Run Test Runner → All safe. Expect local policy passes and App B cases marked `BLOCKED` until the SDK is linked.
6. Do not install this APK on a production payment terminal.
