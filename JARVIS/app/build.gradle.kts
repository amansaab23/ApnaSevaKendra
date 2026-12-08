plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.asglobal.jarvis"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.asglobal.jarvis"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }
}

dependencies {
    implementation("com.github.msnilsen:openwakeword-android:0.1.0")
}
