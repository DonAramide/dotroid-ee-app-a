# 09 — R2 Real Process-Death Recovery

Date: 2026-12-18
Method: real kill of App B's `:ee` process during a live synthetic request (no simulation).

| Step | Time | Observation |
|------|------|-------------|
| Submit `r2-36256a72-7aee-42f7-bc2c-9afdb94ecfd9` | 22:19:05.084 | `ACCEPTED`, `:ee` pid 25567 |
| `am force-stop com.dotroid.ee` | 22:19:05.793 | `:ee` pid 25567 killed 0.7 s after submit; App B services scheduled for restart |
| App A during the outage | 22:19:06.780 | Duplicate call returns `Payment plane is not connected.` (clean failure, no crash) |
| `:ee` restarted | — | New pid 25716, new instance `ee-inst-81b8900d-ac1` |
| t06 recovery read | — | `status=APPROVED`, durable state `CONFIRMED_PROCESSED` |
| t06 replay | — | 3 events (ACCEPTED, PROCESSING, COMPLETED:APPROVED) |
| t06 duplicate submit | — | `DUPLICATE` (no second execution) |

The transaction reached APPROVED before the kill, so this proves durable recovery of a completed
request across process death (`SqlitePaymentJournal`, `ee_payment_journal.db`). It does not cover a
kill while the request is still PROCESSING; the LAB mock processor completes in well under a second.
App B data was not cleared.

Result: **PASS** (completed-request recovery); in-flight PROCESSING kill not reproducible with the LAB mock.

Evidence: `evidence/R2_09_process_death.txt`, `evidence/R2_t06_recoveryAfterProcessDeath.log`
