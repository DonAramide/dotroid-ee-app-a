# 11 — Process death and recovery qualification

**Status:** NOT_RUN

None of the cross-process recovery cases were executed:

- App A process death during an accepted payment
- App B process death during an authorized synthetic payment
- Binder or callback death
- Activity recreation, payment activity closure, backgrounding
- Client timeout versus authoritative status
- Countdown expiry
- Expired, replayed, or unauthorized launch descriptor
- Configuration change during an accepted transaction

App B's database was not erased. Device-owner and provisioning packages, including `com.iips.dotroid`, were not force-stopped. No new financial submission was created by a recovery probe, because no probe was run.

The local recovery rule `mayCreateFinancialRequest = false` passed inside the lab runner as H-00. That is an App A policy test. It is not process-death evidence.
