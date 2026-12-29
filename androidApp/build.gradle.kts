plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.cwd.accountpal"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.cwd.accountpal"
        minSdk = 24
        targetSdk = 36
        versionCode = 8
        versionName = "1.4.0-foundation"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Only a build explicitly given the signing directory may read the release key.
    val signingDirectory = providers.gradleProperty("accountPalSigningDir").orNull
    if (signingDirectory != null) {
        val directory = rootProject.file(signingDirectory)
        signingConfigs.create("production") {
            storeFile = directory.resolve("accountpal-production.p12")
            storeType = "PKCS12"
            keyAlias = "accountpal-production"
            storePassword = directory.resolve("accountpal-production-password.txt").readText().trim()
            keyPassword = storePassword
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".rn"
            buildConfigField("String", "API_BASE_URL", "\"https://localhost:8443/api/mobile/\"")
        }
        release {
            signingConfig = signingConfigs.findByName("production")
            buildConfigField("String", "API_BASE_URL", "\"https://accountpal.tail5a5ebd.ts.net/api/mobile/\"")
        }
    }
}

dependencies {
    implementation(project(":implementation"))
    implementation(project(":feature:accounts"))
    implementation(project(":feature:transactions"))
    implementation(project(":feature:reports"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)

    testImplementation(kotlin("test-junit"))
}
