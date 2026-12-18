# Durable payment journal and recovery

`EeHostApplication` now constructs `SqlitePaymentJournal(context)`. The file is the private database `ee_payment_journal.db` (or an explicit file in tests). API 26/27 `SQLiteDatabase` is used. Room is not used.

Table `payment_journal` has `PRIMARY KEY (durable_app_id, request_id)`. The row stores `transaction_id`, tombstone flag, update time, and one JSON payload with every `PaymentJournalRecord` field plus the event list. Upsert of that row runs in a single SQLite transaction (`CONFLICT_REPLACE`).

Free-form `safeDisplayMessage` and event error text are passed through `SensitiveDataGuard.scrubDisplayText` before write. The payload schema has no PAN, PIN, track, or credential columns. A unit test writes a Luhn-valid test PAN in a display string and checks the reopened database file does not contain those digits.

`listAll()` excludes tombstones. `PaymentOrchestrator.hydrateFromJournal()` still reloads `listAll()` on construction, so a new process with the same file sees prior accepts. `InMemoryPaymentJournal` remains for unit tests. Incomplete-row detection is the shared `PaymentJournalRecord.isIncomplete()` predicate used by recovery.

This journal is not the AES-GCM session journal. It is a private app SQLite file with scrubbed display text, not SQLCipher.

Unit evidence: `SqlitePaymentJournalTest` opens a second `SqlitePaymentJournal` on the same temp file and reads the upserted row; a second `PaymentOrchestrator` on that reopened journal returns `DUPLICATE` for the same caller and `NOT_FOUND` for a different `durableAppId`.
