# Unified caller authentication and trust

## Spec

`UnifiedCallerTrust` parses entries separated by `;` or newlines.

Canonical (entry pin plus payment/config record):

`package|sha256|durableAppId|privCsv|merchants|terminals`

Legacy (entry-plane identity only, empty privileges, null `durableAppId`):

`package=sha256` or `package=sha256a|sha256b`

The whole spec fails closed, with an empty allow-list, on malformed input, a duplicate package, conflicting `durableAppId` for the same package, or any entry for `com.dotroid.ee.integrationlab.untrusted`.

`entryPlanePackageDigests()` is the `Map<package, Set<sha256>>` consumed by `CallerAuthPolicy` in `EeHostService`. `HalTrustConfigParser.parsePackageEntries` is not given the canonical caller spec. It still parses adapter trust, including the two-field form `package|sha256`.

## Runtime

`UnifiedCallerResolver` uses `Binder.getCallingUid()` and `PackageManager` (API 26 `GET_SIGNATURES`, API 28+ signing info). It does not trust a caller-supplied package name. A legacy-only match returns `entry_plane_only` and does not produce a `PaymentCallerContext`.

`EeHostApplication` builds one resolver from `BuildConfig.LAB_TRUSTED_CALLER_SPEC`. `PaymentHostService` and `ConfigurationHostService` call it inside each Binder method.

Configuration methods require the matching privilege: `CONFIG_SCHEMA_READ`, `CONFIG_READ`, `CONFIG_VALIDATE`, and `CONFIG_WRITE` for apply and reset. Missing `CONFIG_WRITE` returns `PaymentErrorCodes.UNAUTHORIZED_CALLER` (2001). Read methods return a JSON unauthorized object and do not return the stored document.

Payment status, cancel, replay, and launch descriptors are keyed by `durableAppId`. A listener filtered to a request id is rejected when that caller does not own the request. Unregister of another app's listener returns unauthorized.

## Debug LAB properties

`gradle.properties`:

- `dotroid.lab.caller.trust` is the App A canonical entry (`appA:integrationlab`, merchants `M1,merch-test-1`, terminals `T1,TID-TEST-001`). That entry does not include `CONFIG_WRITE`, so apply/reset stay unauthorized for this spec.
- `dotroid.lab.adapter.trust=com.dotroid.ee.adapter.topwise|7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d`

An empty adapter spec still yields `discoverAdapters` size 0. The registry records `DISCOVERY_TRUST_CONFIG_MISSING` (or `DISCOVERY_EMPTY_QUERY` when nothing is installed). `TEST_ONLY` rejection on non-LAB channels is unchanged. A Stage A build that requires a blank adapter spec must override `-Pdotroid.lab.adapter.trust=` because the property file now sets a pin.
