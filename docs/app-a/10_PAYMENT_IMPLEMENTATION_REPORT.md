# 10 — Payment implementation report

PAY builds a `TransactionDraft` with a stable request id and correlation id. Amounts are `BigDecimal` converted to minor units. NGN 5000.00 is 500000. `BALANCE_INQUIRY` and `TRANSACTION_STATUS` must be zero. Float and double are not used.

The request row is stored in Room before the gateway is asked to submit. The gateway then returns `NOT_SUBMITTED` / `SDK_ARTIFACT_MISSING`. The screen never paints that as approved.

Transaction types and processor names are the directive catalogue. Processors are labelled `NOT_DISCOVERED` and `UNQUALIFIED`. Primary and secondary choices are preferences only. App A does not send them to NIBSS, Interswitch, Kimono, or any other switch.

Refund, reversal, and status require an original reference. A changed payload for the same request id conflicts in the local ledger and is not retried as a new financial request.

Status and cancel buttons call the gateway and stay blocked. They do not invent an outcome.
