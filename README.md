# Dotroid EE Integration Lab (App A)

Android Kotlin client that qualifies the public integration surface of App B (`com.dotroid.ee`). App A does not execute payments, talk to card schemes, or capture PINs.

The App B repository was not on this machine. The app still builds. LAB builds refuse unapproved certificates and return `SDK_ARTIFACT_MISSING` instead of a financial result. The demo flavor never opens Binder.

## Modules

`app`, `core-model`, `core-common`, `core-ipc`, `core-security`, `core-diagnostics`, `core-storage`, feature modules for home, settings, pay, updates, the AIDL explorer, the test runner, security, and reports, plus `testing-support`.

## Build

See `BUILD_INSTRUCTIONS.md`.

## Safety

- No production flavor.
- No direct processor networking.
- Empty LAB trust rejects every signer.
- QuickMic is marked future and has no cryptography.
- Local test passes are not App B qualification passes.

Qualification write-ups are in `docs/app-a/`. The blocker is `APP_B_INTEGRATION_BLOCKER_REPORT.md`.
