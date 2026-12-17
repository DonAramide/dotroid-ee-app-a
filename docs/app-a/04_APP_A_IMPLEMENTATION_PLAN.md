# 04 — App A implementation plan

The plan is what this tree implements, split by what is done and what is blocked.

| Phase | Exit | State |
| --- | --- | --- |
| A0 Contract discovery | `APP_A_CONTRACT_BASELINE_ESTABLISHED` | Done. Baseline is empty of implemented APIs. |
| A1 Kotlin foundation | `APP_A_KOTLIN_FOUNDATION_READY` | Implemented: Gradle Kotlin DSL, modules, navigation, Material UI, Room, DataStore, unit tests. |
| A2 Secure IPC | `APP_A_SECURE_IPC_INTEGRATION_READY` | Partial. Real bind path exists and refuses unprovisioned trust. Typed calls are blocked. |
| A3 Settings | `APP_A_SETTINGS_QUALIFICATION_READY` | Partial. Every directive property has a local editor. App B apply is blocked. |
| A4 Pay | `APP_A_PAYMENT_QUALIFICATION_READY` | Partial. Request builder, minor units, local ledger. Submit does not reach a processor. |
| A5 Updates | `APP_A_UPDATES_QUALIFICATION_READY` | Partial. Local references and replay controls. No live callback. |
| A6 Explorer and entry | `APP_A_PUBLIC_CONTRACT_COVERAGE_READY` | Inventory coverage of the directive list is complete. Runtime coverage is not. |
| A7 Automated runner | `APP_A_AUTOMATED_QUALIFICATION_READY` | Runner and catalogue exist. Most cases are `BLOCKED` until App B exists. |
| A8 Cross-process | `APP_A_CROSS_PROCESS_QUALIFICATION_PARTIAL` | Not executed. No emulator image and no App B APK. |
| A9 Release candidate | `APP_A_RELEASE_CANDIDATE_READY` | Debug APKs are the deliverable. Release signing is a local LAB keystore step in `BUILD_INSTRUCTIONS.md`. |

Phases were not paused for extra approval. Blocked App B work did not stop the client.
