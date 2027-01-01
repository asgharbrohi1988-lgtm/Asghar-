plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.novaisland.launcher"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.novaisland.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.1-mochi"
    }
}
