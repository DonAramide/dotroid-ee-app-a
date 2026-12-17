# 03 — Mutual trust provisioning report

**Status:** BLOCKED before any trust change  
**App A trust file:** unchanged, `approvedCertificateSha256` is empty  
**App B trust policy:** not modified

## Observed signers

These fingerprints were read from the installed APKs with `apksigner`. They are evidence, not approvals.

| Application | Certificate DN | SHA-256 |
| --- | --- | --- |
| App B `0.5.0-e32` | `C=US, O=Android, CN=Android Debug` | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` |
| App A `1.0.0-lab` | `C=US, O=Android, CN=Android Debug` | `452446bf6ebd69f7a7a76d38efc35f004e94af415a911009addd0e59791907ff` |
| Adapter `0.4.0-phase3c3` | `CN=Dotoid, OU=Enterprise, O=Dotoid, L=Lagos, ST=Lagos, C=NG` | `7a9ff20ebd2839a25f65ffa4bfefa7081eba1076617ed4dd78cac2b768f1d32d` |

App A and App B both use a certificate named Android Debug, and the fingerprints differ. A shared debug name is not signer isolation and is not an approved trust anchor. The earlier on-device connection stopped before `bindService` with: "LAB trust has no approved App B certificate."

## What was not done

- The observed App B fingerprint was not written into `lab_trust.json`.
- App B's caller-allow list was not edited. The authoritative trust-policy mechanism is inside the missing source tree.
- No privilege was granted for entry, payment, status, cancel, events, or configuration.
- Certificate verification was not disabled.
- The untrusted flavor `com.dotroid.ee.integrationlab.untrusted` was not installed, so a wrong-signer rejection test was not run.
- Existing trust anchors were not replaced. None were present in App A's lab trust file.

## Blocker

An approved App B signing identity, distinct from an observed debug certificate, is not available. App B's provisioning API for accepting App A's certificate is not available. Mutual LAB trust is not established. Later phases that require an authenticated bind stay blocked.
