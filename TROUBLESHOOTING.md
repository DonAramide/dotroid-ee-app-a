# Troubleshooting

**Home says NOT_INSTALLED.** Package Manager cannot see `com.dotroid.ee`. Install App B. The `<queries>` entry is already declared.

**Home says UNAUTHORIZED.** `lab_trust.json` has no approved fingerprint, or Connect ran before a pin was added. That is the intended stop. Do not paste the observed fingerprint in without a separate approval.

**Home says CERTIFICATE_MISMATCH.** A pin is configured and the installed signer is different. Do not clear the check.

**A method returns SDK_ARTIFACT_MISSING.** The public AAR is not on the classpath. See `APP_B_INTEGRATION_BLOCKER_REPORT.md`. The call was not sent.

**A timeout appears.** The code is `CLIENT_TIMEOUT_NOT_AUTHORITATIVE`. Query status later. Do not submit the payment again.

**Demo and lab cannot both stay installed.** They share `com.dotroid.ee.integrationlab`. Partner and untrusted use other ids and can stay installed together.

**Gradle uses the wrong JDK.** `gradle.properties` points at Android Studio's JBR 21. JDK 25 on the PATH is not the Gradle JVM.

**No emulator screenshots.** This SDK install has platform-tools and no emulator package or system image.
