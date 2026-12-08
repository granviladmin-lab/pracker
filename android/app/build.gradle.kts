plugins {
    id("com.android.application")
}

android {
    namespace = "app.projecttracker"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.projecttracker"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "1.7"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.activity:activity:1.13.0")
}
