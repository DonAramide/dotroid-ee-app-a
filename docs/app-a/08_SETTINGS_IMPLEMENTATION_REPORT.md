# 08 — Settings implementation report

**Implemented:** a schema-driven local editor for every property name in the directive (branding, amount, transaction, card, processing, result). Boolean rows toggle. Other types open an editor. Presets load into the local draft. Local validation rejects bad colors, ranges, unknown keys, unsafe URI schemes, hidden mandatory amount or result chrome, and contradictory result text.

**Not implemented against App B:** `getConfigurationSchema`, `getEffectiveConfiguration`, `validateConfiguration`, `applyConfiguration`, and `resetConfiguration`. The buttons call the gateway, which records `SDK_ARTIFACT_MISSING`. Reset restores the local draft only and says App B was not reset.

**Open App B SETTINGS** resolves `com.dotroid.ee.action.SETTINGS` and starts it only when an exported component exists. Otherwise it is marked unavailable. App A does not collect App B's admin password.

The preview is an App A draft. It is not a screenshot of App B's PAY activity.
