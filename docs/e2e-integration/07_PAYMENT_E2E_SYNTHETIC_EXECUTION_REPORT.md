# 07 — Payment end-to-end synthetic execution report

**Status:** NOT_RUN as an end-to-end payment  
**Historical client result, retained:** NOT_SUBMITTED

The earlier lab purchase was a blocked client record, not an App B acceptance. It is not reused as a new execution.

| Field | Historical blocked request |
| --- | --- |
| Request id | `12ce5aa6-4b6c-4a65-9117-3a9d72775eaa` |
| Type | PURCHASE |
| Amount | NGN 5000.00, minor units 500000 |
| Merchant / terminal | `labmerchant` / `labterminal` |
| Outcome shown by App A | NOT_SUBMITTED, authoritative false |
| Error | `SDK_ARTIFACT_MISSING` |
| Processor | none selected |
| Launch | descriptor not requested. `com.dotroid.ee.action.PAY` was not started |

`PayActivity` does resolve on the installed App B. It was not opened. The directive forbids using a direct PAY intent as a substitute for `createPaymentLaunchDescriptor`.

The twenty-step lifecycle in the directive, from authenticated connect through synthetic processor outcome and final status query, was not started. There is no typed `submitTransaction`, no proof of an isolated synthetic processor, and no approved trust anchor. Implementing a new LAB processor inside App A would create a substitute payment engine, which is out of authorization.

Production gates inside App B were not opened and were not inspected.
