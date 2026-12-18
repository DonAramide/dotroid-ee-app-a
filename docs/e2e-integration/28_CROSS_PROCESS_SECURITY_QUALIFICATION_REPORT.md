# 28 — Cross-process security qualification (resume)

**Date:** 2026-12-17  
**Device:** HE8558H000567  
**Status:** one-way App A pin evidenced; mutual durable payment auth BLOCKED; cross-caller suite NOT_RUN  
**Production:** NOT_AUTHORIZED

Report 12 remains the earlier NOT_RUN baseline, including the note that the two debug signers differed. This session changed the installed App A signer. The security conclusion is narrower than a full matrix pass.

## Identities on the device for this probe

| Application | Signer SHA-256 | Note |
| --- | --- | --- |
| App B, handover and trust-provisioned rebuild | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` | Android Debug |
| App A after reinstall | `da2fed50eb64056e4a54b2005b5fab6e631ffbe7d721a665f57e95d066a9bb1c` | Same debug certificate. Previous install was `452446bf6ebd69f7a7a76d38efc35f004e94af415a911009addd0e59791907ff` |
| Adapter `0.4.0-phase3c3` | not re-measured this session | Not a caller. Not replaced |

App A and App B now share one Android Debug certificate. The probe's `certificateTrusted` assertion passed, so App A's approved pin matched the installed App B signer, including the colon-versus-hex normalization in `LabTrustConfiguration.matches`. A shared debug certificate is a lab observation. It is not signer-isolation evidence and it is not a production trust anchor.

## Mutual auth

| Direction | Result |
| --- | --- |
| App A trusts App B's signer before bind | EVIDENCED (`certificateTrusted`, suite 2/2) |
| Payment plane bind | EVIDENCED (`payment=true`) |
| Payment caller identity from `LAB_TRUSTED_CALLER_SPEC` | BLOCKED. Finding B-02: `PaymentHostService.resolveCaller()` still uses `durableAppId=payapp:uid-$uid`, `signerSha256=lab-unsigned`, and a fixed privilege set. It does not consume the pipe spec |
| Configuration plane bind | EVIDENCED |
| Entry caller auth | `ENTRY_AUTH_REJECTED`. Finding B-04 |
| Untrusted package `com.dotroid.ee.integrationlab.untrusted` | NOT_RUN. Package not installed. It remains unauthorized |
| Partner package | NOT_RUN. Not installed |
| `CONFIG_WRITE` | not granted by the App A request, and not exercised |

Payment connect is not authenticated durable caller identity. Cross-caller isolation, privilege separation, forwarded Binder handles, and launch-token replay were not run. They stay NOT_RUN. They are not PASS.

## Controls that held

| Control | Result |
| --- | --- |
| External submit while payments are disabled | Rejected. `resultCode=REJECTED`, `payments_disabled`, `launchRequired=false`. Gate was not bypassed |
| Direct App B database access | Not performed |
| Production processor networking from App A | Not performed |
| Sensitive values in the probe log | Token value not logged. No PAN, track, PIN, or key in `EE_E2E_BINDER_PROBE.log` or the Home dump |
| EMV kernel sources | Not modified in this qualification |

## Verdict

| Claim | Verdict |
| --- | --- |
| App A pin matches installed App B signer | EVIDENCED |
| Mutual durable payment authentication | BLOCKED (B-02) |
| Entry trust for the lab caller | BLOCKED (B-04) |
| Cross-caller isolation suite | NOT_RUN |
| Shared debug certificate as production isolation | not accepted |
| Production | NOT_AUTHORIZED |
