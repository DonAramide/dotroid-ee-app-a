# 11 — Payment activity launch report

**Mechanism App A will use once the SDK exists:** `IPaymentService.createPaymentLaunchDescriptor`, then the descriptor App B returns. Activity Result handling belongs with that descriptor.

**Current evidence:** the method is inventoried and executing it returns `SDK_ARTIFACT_MISSING`. PAY does not build a direct intent to an App B activity. There is no stored launch token.

Cases `G-01` through `G-09` are `BLOCKED`. Expired, replayed, and foreign descriptors cannot be tested until App B issues one.

A returned activity result would still be reconciled with `getTransactionStatus`. That call is also blocked, so App A does not treat navigation as financial completion.
