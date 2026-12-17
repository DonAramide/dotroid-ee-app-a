# 12 — Security and trust qualification report

**Status:** NOT_RUN for cross-process security tests

| Test | Result |
| --- | --- |
| Wrong App B certificate rejected by an approved pin | NOT_RUN. No approved pin exists. The empty pin list rejects every signer before bind, which is the current client behavior, not a completed wrong-certificate matrix. |
| Unauthorized App A certificate rejected by App B | NOT_RUN. Untrusted flavor not installed. App B policy not provisioned. |
| Entry privilege cannot pay | NOT_RUN |
| Payment privilege cannot write configuration | NOT_RUN |
| Cross-caller isolation | NOT_RUN. Partner package not installed. |
| Unauthorized callback registration | NOT_RUN |
| Forwarded Binder handle | NOT_RUN |
| Expired or replayed launch descriptor | NOT_RUN |
| Invalid request and oversized payload | NOT_RUN |
| Sensitive-field redaction | Local S-00 passed in the runner. Not an App B log review. |
| No direct App B database access | Held. No App B database was opened. |
| Production-gate bypass | Not attempted |
| Simulator leakage into production | Not attempted. No simulator path was added. |
| Unauthorized processor networking | Not attempted. App A has no INTERNET permission. |

App A `1.0.0-lab` and App B `0.5.0-e32` are both debuggable and both use a certificate whose DN is Android Debug, with different SHA-256 values. The directive says shared Android debug certificates are not sufficient signer-isolation evidence. These two fingerprints differ, but both are debug identities. They were not used as the isolation pair. Release lab keystores already exist under gitignored `lab-signing/` and were not copied into this report.
