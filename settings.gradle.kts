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
include(":feature:auth")
include(":feature:accounts")
include(":feature:transactions")
include(":feature:inbox")
include(":feature:reports")
include(":androidApp")
include(":webApp")
