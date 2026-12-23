plugins { id("com.android.application") }

// A test app that asks for every kind of access and can download one file. The tests switch each kind on and off,
// make it download a file of a known size, and check what is read.
android {
    namespace = "tessera.fixture"
    compileSdk = 37
    defaultConfig { applicationId = "tessera.fixture"; minSdk = 29; targetSdk = 37; versionCode = 1; versionName = "1" }
}
