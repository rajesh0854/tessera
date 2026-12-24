plugins { id("com.android.library") }

// Only the permissions that photo cleanup needs. Building with -Pphotos=false leaves this out, and the cleanup with it.
android {
    namespace = "tessera.photos"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 29 }
}
