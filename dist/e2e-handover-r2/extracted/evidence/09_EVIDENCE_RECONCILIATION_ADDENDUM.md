# 09 — Evidence Reconciliation Addendum

**Date:** 2026-12-17  
**Note:** Historical App A reports (`21_*`, `30_*`, trust/remediation requests) were **not present** as files on this host under `C:\dev\dotroid-ee-app-a` (only the r1 bundle zip). This addendum reconciles the **directive-embedded evidence** with Phase 8B corrections. Historical documents are not rewritten.

## Timeline of sessions (logical)

| Session | Trust format | Outcome |
|---------|--------------|---------|
| Original blocked baseline | None / unverified | Planes unbound; SDK missing |
| Pipe-format trust session | `package\|sha256\|…` payment-oriented | Partial payment trust; entry format mismatch reported |
| Entry-format trust session | `package=sha256` in gradle | Entry + 3-plane Binder connected; SETTINGS/UPDATES PASS; payment still placeholder UID; adapters=0 |
| Phase 8B corrected trust | Canonical unified pipe + entry export of package→digests; adapter trust pin | Source complete; runtime HIL with r2 APK pending |

## Classification corrections

| Topic | Prior misread | Corrected classification |
|-------|---------------|--------------------------|
| Three-plane Binder connected | Sometimes treated as full auth | **Binder connected ≠ caller authenticated ≠ caller authorized** |
| Payment submit PAYMENTS_DISABLED | Treated as total payment failure | Ordinary financial path correctly gated; LAB synthetic is separate capability |
| discoverAdapters=0 | Sometimes blamed on caller trust | **Separate adapter trust / HAL handshake** blocker |
| SETTINGS/UPDATES | Were blocked on r0 installed APK | Token-gated launch PASS in prior App A session after r1 |

## Layer model (normative going forward)

1. Binder connected  
2. Caller authenticated (package + cert)  
3. Caller authorized (privileges / entitlements)  
4. Adapter discovered  
5. Hardware ready  
6. Synthetic payment enabled  
7. Payment accepted  
8. Payment completed  

Do not collapse these layers in qualification tables.
