# 15 — Automated test catalogue

The in-app runner executes `QualificationCatalog`. Groups:

- A Discovery — real Package Manager checks, plus blocked protocol checks
- B Configuration — App B calls blocked; local precedence and snapshot are `APP_A_POLICY`
- C Payment — blocked synthetic scenarios
- D Idempotency — App B cases blocked; local ledger is `D-00`
- E Routing — blocked; App A does not implement a router
- F Events — App B cases blocked; local sequence tracker is `F-00`
- G Launch — blocked
- H Recovery — App B and device cases blocked; local policy is `H-00`
- I Entry — blocked
- J UI — blocked, no device observation
- S Security — blocked against App B; redaction is `S-00`; QuickMic is `NOT_APPLICABLE`
- Contract — one blocked case per directive method

`BLOCKED` and `NOT_RUN` are never counted as `PASS`. `CoverageCalculator` unit test locks that rule.

JVM tests in `CorePolicyTest` cover money, redaction, sequence, replay pages, precedence, snapshot freeze, ledger, recovery, timeout classification, and the connection decider. Those results are local policy evidence. They are recorded in `TEST_RESULTS.json` when the Gradle test task has been run.

UI Automator source is `CrossProcessProbeTest`. It skips visual checks when App B is absent. It was not executed in this session because no device or emulator image is installed.
