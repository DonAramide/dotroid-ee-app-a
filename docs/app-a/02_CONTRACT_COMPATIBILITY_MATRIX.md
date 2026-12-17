# 02 — Contract compatibility matrix

| Topic | Directive | Observed implementation | App A behaviour |
| --- | --- | --- | --- |
| Package `com.dotroid.ee` | Required | Not installed here | Package Manager probe. Absence is `NOT_INSTALLED`, not `CONNECTED`. |
| Payment protocol v1.1 | Required | Not observable | Shown as expected and unverified. Negotiation is blocked. |
| Three bind actions | Named as families | Manifest not available | Used only as explicit package-scoped intents. A resolved action is still not trusted without a pin. |
| Typed SDK methods | Public AARs | AARs absent | `SDK_ARTIFACT_MISSING`. No reflection and no guessed transaction codes. |
| Parcelables | Must come from the SDK | Not copied | Not reimplemented. |
| Configuration schema | Read from App B | Not readable | Local editor uses directive property names and labels the source `DIRECTIVE_NAMES_UNVERIFIED`. |
| QuickMic | Future | No contract | `NOT_AVAILABLE` / `FUTURE_INTEGRATION`. |
| Production gates | Must stay closed | App B not present, so gates were not changed | App A has no production execution variant and no switch clients. |

No row is a `CONTRACT_MISMATCH` yet, because there is no implemented signature to differ from. Absence is not rewritten as compatibility.
