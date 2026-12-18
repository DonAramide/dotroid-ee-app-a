# 08 — R2 Integrated PAY + Hardware

Date: 2026-12-18

Result: **NOT_RUN (gated)**.

An integrated card-present payment requires `CARD_PRESENT_ENABLED=true` in App B and a card read
completed by the adapter. Both preconditions are absent by design:

- App B production gates remain `PAYMENTS_DISABLED=true`, `CARD_PRESENT_ENABLED=false`,
  `PRODUCTION_QUALIFIED=false` (confirmed by `getCapabilities` in t01).
- Live financial transactions, real card or PIN acquisition and production processors are not
  authorised.
- R2.7 did not obtain an ATR (RR-10), so no card-read event exists to feed a payment.

The synthetic PAY path (`04_R2_SYNTHETIC_PAY.md`) and non-financial detection (`07_R2_PHYSICAL_HIL.md`)
were qualified separately. Combining them needs an owner decision and an App B build that permits
LAB card-present synthetic execution.
