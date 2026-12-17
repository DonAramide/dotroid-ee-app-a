# 03 — App B dependency manifest

| Artifact | Required | Resolved | SHA-256 |
| --- | --- | --- | --- |
| ee-payment-api | Yes | Missing | — |
| ee-payment-client | Yes | Missing | — |
| ee-ipc-api | Yes, entry plane only | Missing | — |
| ee-ipc-client | Yes, entry plane only | Missing | — |

App A does not depend on `ee-app`, `ee-core`, processor modules, HAL classes, private cryptography, or App B's database.

`SdkArtifacts.PRESENT` is `false`. A missing artifact is a blocker, not a fake client that returns approved transactions.

When AARs arrive, record their SHA-256 in this file before the LAB variant is called integrated.
