# App B integration blocker

**Dependency:** App B public SDK and repository.  
**Expected:** `C:\dev\dotroid-emv-engine` contains the checked-in AIDL, public Parcelables, `ee-payment-api`, `ee-payment-client`, `ee-ipc-api`, and `ee-ipc-client`, plus the manifest component names.  
**Actual:** That directory is not on this machine. No AIDL file and no payment AAR were found under the searched developer trees.  
**Effect:** App A can install, can ask Package Manager whether `com.dotroid.ee` is present, and can refuse unapproved certificates. It cannot make a typed Binder call, negotiate a protocol, submit a synthetic transaction, or render App B's PAY activity.  
**What App A does instead:** every public method the directive names is inventoried as `DOCUMENTED_NOT_IMPLEMENTED` and returns `SDK_ARTIFACT_MISSING`. No financial outcome is fabricated.  
**Remediation:** place the App B repository at `C:\dev\dotroid-emv-engine` or provide versioned AARs and their SHA-256 checksums. Re-run discovery against the real AIDL before changing any signature in App A. Do not patch App B from this project.

App A was not given, and does not contain, App B private source.
