pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            url = uri("${rootDir}/dist/e2e-r8r2/maven")
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "dotroid-ee-app-a"

include(
    ":app",
    ":core-common",
    ":core-model",
    ":core-ipc",
    ":core-security",
    ":core-diagnostics",
    ":core-storage",
    ":feature-home",
    ":feature-settings",
    ":feature-pay",
    ":feature-updates",
    ":feature-aidl-explorer",
    ":feature-test-runner",
    ":feature-security-tests",
    ":feature-reports",
    ":testing-support",
    ":r84-fixture",
)
