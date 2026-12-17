# 17 — Processor routing test report

App A does not contain a payment router. SAFE_ONLY is stored on the draft as a preference string for App B.

The PAY screen shows:

- requested primary processor
- requested secondary processor
- actual selected processor: not selected
- attempt count: not available
- submission certainty: not submitted
- routing decision: not attempted
- fallback: not attempted

Cases `E-01` through `E-12` are `BLOCKED`. A processor id in the spinner is not evidence that NIBSS, Interswitch, Kimono, RexConnect, or a transfer processor is integrated. `MOCK_PROCESSOR` is in the same unqualified list.

App A has no socket, HTTP client, or switch credential for those processors.
