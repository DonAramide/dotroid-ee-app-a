# 18 — Idempotency and recovery report

**Local ledger (tested):** the same request id and fingerprint returns `ReplayOriginal`. The same id with a different fingerprint returns `Conflict` and PAY stops. This protects the operator from accidentally changing a payload. It is not App B's idempotency store. Cases `D-01` through `D-08` stay `BLOCKED`. `D-00` is the local test.

**Recovery (tested):** `RecoveryPolicy.mayCreateFinancialRequest` is false for process death, timeout, callback loss, countdown expiry, and activity close. The startup path loads saved Room references and, on the LAB flavor only, reconnects. Reconnect cannot call `submitTransaction` successfully while the SDK is missing.

Request ids are not regenerated during that recovery. The duplicate checkbox is the only way to keep an id on purpose.

Unknown outcomes are not converted into approvals. A client timeout is classified `CLIENT_TIMEOUT_NOT_AUTHORITATIVE`.
