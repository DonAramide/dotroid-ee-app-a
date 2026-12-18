# 06 — Product UI and Payment Lifecycle Report

## Surfaces preserved

| Surface | Contract | Status |
|---------|----------|--------|
| HOME | MAIN/LAUNCHER | PRESERVED |
| SETTINGS | `com.dotroid.ee.action.SETTINGS` + product UI token | PRESERVED (prior E2E PASS) |
| UPDATES | `com.dotroid.ee.action.UPDATES` + product UI token; caller-scoped | PRESERVED (prior E2E PASS) |
| PAY | `com.dotroid.ee.action.PAY` + payment launch token | Source READY; runtime with LAB synthetic **unit-verified**; device HIL NOT_RUN this session |

## PAY lifecycle (LAB synthetic path)

When `LAB_SYNTHETIC_EXECUTION_ENABLED=true` and caller entitled:

1. `submitTransaction` → ACCEPTED + engine transactionId + launchDescriptor  
2. App A launches PAY with one-shot token  
3. PayActivity redeems token (ignores amount/type extras)  
4. Mock processor executes; events prefixed `[LAB]`  
5. Status / replay / UPDATES see durable journal records  

Ordinary path without LAB synthetic flag still returns `PAYMENTS_DISABLED`.

## SETTINGS / configuration

- Schema and effective config readable with CONFIG_* privileges  
- CONFIG_WRITE not granted to App A LAB identity → apply/reset unauthorized by design  
- Snapshot isolation on ACCEPTED unchanged  

## Evidence classes

| Class | This session |
|-------|--------------|
| Tokenized SETTINGS/UPDATES | Prior App A session PASS (carry forward) |
| Synthetic PAY on device | NOT_RUN — requires r2 APK install |
| SIMULATED_CARD vs PHYSICAL_TEST_CARD | Distinguished in reports; physical NOT_RUN |
