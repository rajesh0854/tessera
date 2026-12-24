plugins { id("com.android.application") }

// An app that does nothing but look like the kind a scammer asks for: it comes from a file and can be given the right to read the screen.
android {
    namespace = "tessera.bait"
    compileSdk = 37
    defaultConfig { applicationId = "tessera.bait"; minSdk = 29; targetSdk = 37; versionCode = 1; versionName = "1" }
}
