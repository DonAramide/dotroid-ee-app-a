import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.dotroid.ee.integrationlab"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dotroid.ee.integrationlab"
        minSdk = 26
        targetSdk = 35
        versionCode = 24
        versionName = "1.0.18-institute-card"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("demo") {
            dimension = "distribution"
            versionNameSuffix = "-demo"
            buildConfigField("String", "EXECUTION_MODE", "\"DEMO\"")
            buildConfigField("String", "CLIENT_ROLE", "\"PRIMARY\"")
        }
        create("lab") {
            dimension = "distribution"
            versionNameSuffix = "-lab"
            buildConfigField("String", "EXECUTION_MODE", "\"LAB\"")
            buildConfigField("String", "CLIENT_ROLE", "\"PRIMARY\"")
        }
        create("partner") {
            dimension = "distribution"
            applicationId = "com.dotroid.ee.integrationlab.partner"
            versionNameSuffix = "-partner"
            buildConfigField("String", "EXECUTION_MODE", "\"LAB\"")
            buildConfigField("String", "CLIENT_ROLE", "\"PARTNER\"")
        }
        create("untrusted") {
            dimension = "distribution"
            applicationId = "com.dotroid.ee.integrationlab.untrusted"
            versionNameSuffix = "-untrusted"
            buildConfigField("String", "EXECUTION_MODE", "\"LAB\"")
            buildConfigField("String", "CLIENT_ROLE", "\"UNTRUSTED\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    val signingFile = rootProject.file("lab-signing/signing.properties")
    if (signingFile.exists()) {
        val props = Properties()
        signingFile.inputStream().use { props.load(it) }
        signingConfigs {
            listOf("lab", "partner", "untrusted").forEach { name ->
                create(name) {
                    storeFile = rootProject.file(props.getProperty("$name.storeFile"))
                    storePassword = props.getProperty("$name.storePassword")
                    keyAlias = props.getProperty("$name.keyAlias")
                    keyPassword = props.getProperty("$name.keyPassword")
                }
            }
        }
        productFlavors.getByName("lab").signingConfig = signingConfigs.getByName("lab")
        productFlavors.getByName("partner").signingConfig = signingConfigs.getByName("partner")
        productFlavors.getByName("untrusted").signingConfig = signingConfigs.getByName("untrusted")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core-common"))
    implementation(project(":core-model"))
    implementation(project(":core-ipc"))
    implementation(project(":core-security"))
    implementation(project(":core-diagnostics"))
    implementation(project(":core-storage"))
    implementation(project(":feature-home"))
    implementation(project(":feature-settings"))
    implementation(project(":feature-pay"))
    implementation(project(":feature-updates"))
    implementation(project(":feature-aidl-explorer"))
    implementation(project(":feature-test-runner"))
    implementation(project(":feature-security-tests"))
    implementation(project(":feature-reports"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.coroutines.android)
    implementation(libs.room.runtime)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation("com.dotroid.ee:ee-payment-api:0.5.13-receipt-lab")
    androidTestImplementation("com.dotroid.ee:ee-payment-client:0.5.13-receipt-lab")
}
