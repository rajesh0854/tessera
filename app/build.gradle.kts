plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

// Google Play has to agree to photo access. If it doesn't, -Pphotos=false builds the app without photo cleanup.
val photos = (findProperty("photos") ?: "true").toString() != "false"

android {
    namespace = "tessera.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "tessera.app"
        minSdk = 29
        targetSdk = 37
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "2.0"
        buildConfigField("boolean", "PHOTOS", "$photos")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true; buildConfig = true }
    // This key is public, like the rest of the project. It only lets one test build replace another without losing
    // its history. The version for Google Play is signed with a key that never comes near this repository.
    signingConfigs { create("tests") { storeFile = file("test-builds.keystore"); storePassword = "tessera"; keyAlias = "tests"; keyPassword = "tessera" } }
    buildTypes {
        debug { signingConfig = signingConfigs["tests"] }
        release { signingConfig = signingConfigs["tests"]; isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) }
    }
}
dependencies {
    implementation(project(":ui"))
    implementation(project(":reader"))
    if (photos) implementation(project(":photos"))
    implementation("androidx.activity:activity-compose:1.12.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
