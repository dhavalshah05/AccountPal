pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "accountPal-kmp"
include(":api")
include(":implementation")
include(":feature:accounts")
include(":webApp")
