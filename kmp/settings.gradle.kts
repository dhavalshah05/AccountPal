pluginManagement {
    // AGP 9.2.1 bundles an R8 version that cannot read Kotlin 2.5 metadata.
    buildscript {
        repositories {
            google()
            mavenCentral()
        }
        dependencies {
            classpath("com.android.tools:r8:9.6.3")
        }
    }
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
