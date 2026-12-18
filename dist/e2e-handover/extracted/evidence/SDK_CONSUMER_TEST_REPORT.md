# SDK_CONSUMER_TEST_REPORT

- Independent project: evidence/sdk-consumer-smoke
- Depends only on exported Maven coords com.dotroid.ee:*-0.5.0-e32
- Task: :app:compileDebugKotlin
- Result: BUILD SUCCESSFUL
- Verified: Kotlin compile, public class resolution, Parcelables, AIDL Stub, PaymentClient/ConfigurationClient/EeIpcClient construction, API 26/27 minSdk
- Classification: COMPILE_SMOKE_PASS — not runtime Binder qualification
