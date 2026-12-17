# 22 — Build and release manifest

**Build:** Gradle 8.14, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compileSdk 35, minSdk 26, targetSdk 35.  
**Result:** `BUILD SUCCESSFUL` for unit tests and the APKs below.  
**JVM tests:** `CorePolicyTest` 20 tests, 0 failures.

Debug builds of `lab`, `partner`, and `untrusted` use the Android debug certificate. They were checked with apksigner. Release builds use separate LAB keystores, and those certificates differ. Keystores and passwords are gitignored. They are not App B keys. A debug partner build cannot prove a wrong-signer rejection against the debug lab build, because they share the debug certificate. The release pair can, once App B is present.

| APK | Application id | Role |
| --- | --- | --- |
| dotroid-ee-integration-lab-1.0.0-demo-debug.apk | com.dotroid.ee.integrationlab | UI walkthrough, no Binder |
| dotroid-ee-integration-lab-1.0.0-lab-debug.apk | com.dotroid.ee.integrationlab | Primary LAB client |
| dotroid-ee-integration-lab-1.0.0-lab-release.apk | com.dotroid.ee.integrationlab | Signed LAB release |
| dotroid-ee-integration-lab-1.0.0-partner-debug.apk | com.dotroid.ee.integrationlab.partner | Second LAB identity |
| dotroid-ee-integration-lab-1.0.0-partner-release.apk | com.dotroid.ee.integrationlab.partner | Distinct release signer |
| dotroid-ee-integration-lab-1.0.0-untrusted-debug.apk | com.dotroid.ee.integrationlab.untrusted | Rejected-identity candidate |
| dotroid-ee-integration-lab-1.0.0-untrusted-release.apk | com.dotroid.ee.integrationlab.untrusted | Distinct release signer |

Release certificate SHA-256:

- lab `738bea68c0419198e80ab37567c7943bf13df17f77f21bd91a323894b2ea20f6`
- partner `70e8f77db277f63771010fec0596f17cb0dda90cf9912ed2ee17430c8658b4fe`
- untrusted `68a8f63499422083d59e4518d997d75a9544567fb3b6df40fa96af58a180f3f7`

File SHA-256 values are in `dist/app-a/SHA256SUMS.txt` after the final copy. No App B private source is in this tree. SDK AAR checksums are empty because the AARs were not found.
