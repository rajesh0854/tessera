plugins { id("com.android.library") }

android {
    namespace = "tessera.reader"
    compileSdk = 37
    defaultConfig { minSdk = 29 }
}
dependencies { api("tessera:core") }
