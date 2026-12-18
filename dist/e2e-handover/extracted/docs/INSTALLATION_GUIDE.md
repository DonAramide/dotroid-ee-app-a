# Installation Guide

1. Extract `dotroid-ee-app-b-integration-bundle.zip`.
2. Verify `SHA256SUMS.txt`.
3. Compare `trust/APP_B_SIGNER_SHA256.txt` with installed App B signer before update.
4. If signer differs: **SIGNER_CONFLICT** — do not uninstall without owner authorization.
5. If signer matches and versionCode allows: `adb install -r apk/dotroid-ee-lab.apk`.
6. Keep installed Topwise adapter `com.dotroid.ee.adapter.topwise` `0.4.0-phase3c3` unless owner authorizes replacement.
7. Point App A Gradle at `maven/` or copy `public-sdk/*.aar`.
8. Provision LAB caller trust for `com.dotroid.ee.integrationlab` (see trust guide).
