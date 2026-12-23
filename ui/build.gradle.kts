plugins { id("com.android.library"); id("org.jetbrains.kotlin.plugin.compose") }

android {
    namespace = "tessera.ui"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { minSdk = 29 }
    buildFeatures { compose = true }
}
dependencies {
    api("tessera:core")
    api(platform("androidx.compose:compose-bom:2026.11.01"))
    // Only what the screens are drawn with. The three designs bring their own buttons, lists and bars.
    api("androidx.compose.foundation:foundation")
    api("androidx.compose.animation:animation")
    api("androidx.compose.ui:ui")
}
