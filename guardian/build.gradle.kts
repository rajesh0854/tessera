plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

fun given(name: String) = (findProperty(name) ?: "").toString()
// -Pstore=true makes the build for Google Play. Every other build is for testing: its unlock opens without paying and the
// address of the alert service can be typed in.
val store = given("store") == "true"

android {
    namespace = "tessera.guardian"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "tessera.guardian"
        minSdk = 29
        targetSdk = 37
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0"
        buildConfigField("boolean", "FOR_TESTS", "${!store}")
        buildConfigField("String", "SERVER", "\"${given("guardianServer")}\"")
        // From the Firebase project's own settings page. They name the project and are no secret. Without them the app asks for news every 15 minutes.
        for ((k, v) in listOf("FIREBASE_APP" to "firebaseApp", "FIREBASE_KEY" to "firebaseKey", "FIREBASE_PROJECT" to "firebaseProject", "FIREBASE_SENDER" to "firebaseSender")) buildConfigField("String", k, "\"${given(v)}\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    signingConfigs { create("tests") { storeFile = file("../app/test-builds.keystore"); storePassword = "tessera"; keyAlias = "tests"; keyPassword = "tessera" } }
    buildTypes {
        debug { signingConfig = signingConfigs["tests"] }
        release { signingConfig = signingConfigs["tests"]; isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) }
        // Two copies that fit on one virtual phone, one as the parent's and one as the family's. They look for the service on the computer itself.
        for (who in listOf("one", "two")) create(who) { initWith(getByName("release")); applicationIdSuffix = ".$who"; matchingFallbacks += "release"; buildConfigField("String", "SERVER", "\"http://127.0.0.1:8787\"") }
    }
    sourceSets["main"].kotlin.directories.add("src/screens/kotlin")
}
dependencies {
    implementation(project(":ui"))
    implementation(project(":reader"))
    implementation("androidx.activity:activity-compose:1.12.2")
    // Google's libraries bring a very old one along, in which asking for a permission doesn't work.
    implementation("androidx.fragment:fragment:1.8.9")
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.android.billingclient:billing:9.2.1")
}
