# 09 — Configuration property coverage

Source label: `DIRECTIVE_NAMES_UNVERIFIED`. Count: 52 properties in `ConfigurationCatalog`. Each has an editor or a read-only style row (booleans toggle, the rest edit). None have been read from App B, so effective value, source layer, and lock state from the engine are unknown.

Mandatory local rules:

- `showAmount` and `showCurrency` cannot be set false.
- `showResultScreen` and `showResponseCode` cannot be set false.
- Failure text must not say approved, and success text must not say declined.
- Image URIs must be `content:` or `android.resource:`.

Precedence is implemented as a local model and unit tested: mandatory policy, then locks, then transaction override, then application, then admin default, then built-in default. Explicit null does not fall through. A frozen snapshot does not follow later draft edits.

Those tests do not prove App B enforces the same order. The App B cases `B-01` through `B-11` are `BLOCKED`.
