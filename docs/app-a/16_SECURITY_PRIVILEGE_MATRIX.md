# 16 — Security privilege matrix

| Id | Privileges | Expected | Status |
| --- | --- | --- | --- |
| S-01 | ENTRY_ACCESS | Entry only | BLOCKED |
| S-02 | PAYMENT_SUBMIT | Submit does not imply listen | BLOCKED |
| S-03 | PAYMENT_STATUS_READ | Status without submit | BLOCKED |
| S-04 | PAYMENT_EVENT_LISTEN | Events without submit | BLOCKED |
| S-05 | CONFIG_READ | Read without write | BLOCKED |
| S-06 | CONFIG_WRITE | Locks and mandatory policy still win | BLOCKED |
| S-07 | PAYMENT_SUBMIT + PAYMENT_EVENT_LISTEN | Both required for callback submit | BLOCKED |
| S-08 | Untrusted package | Rejected | BLOCKED |
| S-09 | Right package, wrong signer | Rejected | BLOCKED |
| S-10 | Revoked identity | Rejected | BLOCKED |
| S-11 | Expired trust | Rejected | BLOCKED |
| S-12 | Other app's transaction | Isolated | BLOCKED |
| S-13 | Other app's callback | Isolated | BLOCKED |
| S-14 | Unauthorized configuration scope | Rejected | BLOCKED |

App A policy that is tested without App B:

- Empty trust does not become `CONNECTED` (`ConnectionDecider`, case `A-06` / `LOCAL_TRUST`).
- Redaction drops `pin`, `pan`, track, CVV, and launch token keys (`S-00`).
- Diagnostics persist only allowlisted fields.

No production trust file was edited. Certificate verification is not disabled. The untrusted variant is a separate application id so a later lab can show that a familiar-looking package name is still rejected when the signer is not pinned.
