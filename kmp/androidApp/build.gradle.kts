import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProperties = Properties()
val localFile = rootProject.file("local.properties")
if (localFile.isFile) localFile.inputStream().use(localProperties::load)

fun googleClientId(property: String): String {
    val id = providers.gradleProperty(property).orNull ?: localProperties.getProperty(property, "")
    if (property == "productionGoogleWebClientId" && providers.gradleProperty("accountPalSigningDir").isPresent) {
        require(id.isNotBlank()) { "Set productionGoogleWebClientId before signing a release." }
    }
    require(id.all { it.isLetterOrDigit() || it in ".-_" }) { "Invalid $property" }
    return "\"$id\""
}

android {
    namespace = "dev.cwd.accountpal"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.cwd.accountpal"
        minSdk = 24
        targetSdk = 36
        versionCode = providers.gradleProperty("accountPalVersionCode").orNull?.toInt() ?: 8
        versionName = providers.gradleProperty("accountPalVersionName").orNull ?: "1.4.0-foundation"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", googleClientId("googleWebClientId"))
            buildConfigField("String", "API_BASE_URL", "\"http://localhost:8080/api/mobile/\"")
        }
        release {
            signingConfig = signingConfigs.findByName("production")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", googleClientId("productionGoogleWebClientId"))
            buildConfigField("String", "API_BASE_URL", "\"https://accountpal.tail5a5ebd.ts.net/api/mobile/\"")
        }
    }
}

dependencies {
    implementation(project(":implementation"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:accounts"))
    implementation(project(":feature:transactions"))
    implementation(project(":feature:reports"))
    implementation(project(":feature:inbox"))
    implementation(libs.androidx.work.runtime)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.id)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)

    testImplementation(kotlin("test-junit"))
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
