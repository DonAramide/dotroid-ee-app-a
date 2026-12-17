# 07 — Connection and trust guide

Approved pins live in `app/src/main/assets/lab_trust.json` under `approvedCertificateSha256`. The shipped file is an empty array.

Empty means reject all. Connect stops at `UNAUTHORIZED` before `bindService`. A fingerprint read from an installed App B is shown to the operator and is not written back into the asset.

To provision a LAB pin:

1. Install the App B build that the lab intends to trust.
2. Read the SHA-256 signer from the home certificate row.
3. Confirm that fingerprint out of band.
4. Put it in `lab_trust.json` and rebuild the LAB variant.
5. Connect again. A mismatch stays `CERTIFICATE_MISMATCH` and still does not bind.

Do not reuse an App B production key. App A debug builds use the Android debug keystore. A separate LAB release keystore is created outside git. See `BUILD_INSTRUCTIONS.md`.

Partner and untrusted variants are separate application ids:

- `com.dotroid.ee.integrationlab`
- `com.dotroid.ee.integrationlab.partner`
- `com.dotroid.ee.integrationlab.untrusted`

Possession of a Binder handle is not treated as authorization. The gateway returns before bind when trust fails, and it still will not call payment methods without the SDK.
