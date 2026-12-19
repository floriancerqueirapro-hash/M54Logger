plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.m54logger"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.m54logger"
        minSdk = 26
        targetSdk = 30
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
