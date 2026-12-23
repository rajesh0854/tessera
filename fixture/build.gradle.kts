plugins { id("com.android.application") }

// An empty app that asks for every kind of access. The tests switch each one on and off and check what is read.
android {
    namespace = "tessera.fixture"
    compileSdk = 37
    defaultConfig { applicationId = "tessera.fixture"; minSdk = 29; targetSdk = 37; versionCode = 1; versionName = "1" }
}
