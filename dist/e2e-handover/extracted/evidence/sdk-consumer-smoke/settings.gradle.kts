pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven { url = uri("${rootDir}/../../maven") }
        google()
        mavenCentral()
    }
}
rootProject.name = "ee-sdk-consumer-smoke"
include(":app")
