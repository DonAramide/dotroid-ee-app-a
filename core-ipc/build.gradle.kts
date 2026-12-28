plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.dotroid.ee.integrationlab.ipc"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":core-model"))
    implementation(project(":core-common"))
    implementation(project(":core-security"))
    implementation(project(":core-diagnostics"))
    implementation(libs.coroutines.android)
    implementation("com.dotroid.ee:ee-payment-api:0.5.13-receipt-lab")
    implementation("com.dotroid.ee:ee-payment-client:0.5.13-receipt-lab")
    implementation("com.dotroid.ee:ee-ipc-api:0.5.12-r8r2-lab")
    implementation("com.dotroid.ee:ee-ipc-client:0.5.12-r8r2-lab")
    testImplementation(libs.junit)
}
