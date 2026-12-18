plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.dotroid.ee.sdksmoke"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.dotroid.ee.sdksmoke"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0-smoke"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.dotroid.ee:ee-payment-api:0.5.0-e32")
    implementation("com.dotroid.ee:ee-payment-client:0.5.0-e32")
    implementation("com.dotroid.ee:ee-ipc-api:0.5.0-e32")
    implementation("com.dotroid.ee:ee-ipc-client:0.5.0-e32")
}
