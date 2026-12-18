# 12 — R2 Final Acceptance Matrix

Date: 2026-12-18. Machine-readable copy: `R2_ACCEPTANCE_MATRIX.json`.

| ID | Item | Status | Ref |
|----|------|--------|-----|
| R2.0 | Baseline and artifact verification | PASS | 00 |
| R2.1 | SDK upgrade to 0.5.1-e32-lab | PASS | 01 |
| R2.2 | Three-plane Binder, CERTIFICATE_MATCH, protocol 1001 | PASS | 02 |
| R2.3a | Configuration schema, effective config, validate | PASS | 03 |
| R2.3b | apply/reset refused without CONFIG_WRITE | PASS | 03 |
| R2.3c | SETTINGS one-shot token, replay refused | PASS | 03 |
| R2.4a | Synthetic NGN 500000 PURCHASE → APPROVED | PASS | 04 |
| R2.4b | Idempotency DUPLICATE / CONFLICT | PASS | 04 |
| R2.4c | PAY launch, replayed and forged token denied | PASS | 04 |
| R2.4d | Events delivered to submit callback | FAIL (App B) | RR-09 |
| R2.4e | Cancel after APPROVED refused | FAIL (App B) | RR-08 |
| R2.4f | Synthetic decline path | NOT_RUN | RR-05 |
| R2.5 | Event replay and UPDATES | PASS | 05 |
| R2.6 | Topwise discovery, adapter auth, HAL handshake | PASS | 06 |
| R2.7a | Entry-session lifecycle | PASS | 07 |
| R2.7b | Physical contact presence sensing | PASS | 07 |
| R2.7c | Card ATR / detection event | BLOCKED | RR-10 |
| R2.8 | Integrated PAY + hardware | NOT_RUN (gated) | 08 |
| R2.9 | Real process-death recovery | PASS | 09 |
| R2.10a | Scope and safety rejections | PASS | 10 |
| R2.10b | Untrusted caller rejected | PASS | 10 |
| R2.10c | Untrusted config-plane reads | NOT_RUN | 10 |
| R2.11 | Regression | PASS | 11 |
| R2.13 | LAB synthetic window closed | BLOCKED | RR-03 |
| R2.G | Production gates preserved | PASS | 14 |

**Totals: PASS 18 / FAIL 2 / BLOCKED 2 / NOT_RUN 3 (25 rows).** Both FAIL rows are App B defects
observed through the public contract; no App A defect remains open.
