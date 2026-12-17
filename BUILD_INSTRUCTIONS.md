# Build instructions

Requirements on this machine:

- Android SDK at `%LOCALAPPDATA%\Android\Sdk` (platforms 35, build-tools 35.0.0)
- JDK 21 at `C:\Program Files\Android Studio1\jbr` (set as `org.gradle.java.home`)
- Gradle wrapper 8.14

From `C:\dev\dotroid-ee-app-a`:

```
gradlew.bat :core-model:testDebugUnitTest
gradlew.bat :app:assembleDemoDebug :app:assembleLabDebug :app:assemblePartnerDebug :app:assembleUntrustedDebug
```

Flavors:

| Variant | Application id | Binder |
| --- | --- | --- |
| demoDebug | com.dotroid.ee.integrationlab | No |
| labDebug | com.dotroid.ee.integrationlab | Yes, after an approved pin |
| partnerDebug | com.dotroid.ee.integrationlab.partner | Yes, after an approved pin |
| untrustedDebug | com.dotroid.ee.integrationlab.untrusted | Yes, after an approved pin |

`demoDebug`, `labDebug`, `partnerDebug`, and `untrustedDebug` are signed with the Android debug keystore. `labRelease`, `partnerRelease`, and `untrustedRelease` use three different gitignored LAB keystores when `lab-signing/signing.properties` exists. Debug builds do not need that file. Release builds do.

Generate the keystores outside git:

```
keytool -genkeypair -keystore lab-signing\app-a-lab.jks -alias app-a-lab -keyalg RSA -keysize 2048 -validity 3650
keytool -genkeypair -keystore lab-signing\app-a-partner.jks -alias app-a-partner -keyalg RSA -keysize 2048 -validity 3650
keytool -genkeypair -keystore lab-signing\app-a-untrusted.jks -alias app-a-untrusted -keyalg RSA -keysize 2048 -validity 3650
```

Put the paths and passwords in `lab-signing/signing.properties` using the `lab.`, `partner.`, and `untrusted.` prefixes (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Do not commit that file or reuse an App B key.

APKs are produced under `app/build/outputs/apk/`. Copy the ones you intend to hand over into `dist/app-a/` and record SHA-256.
