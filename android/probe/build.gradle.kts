plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Issue #2 capability probe: a separate, throwaway app. Never merged into the launcher.
android {
    namespace = "com.longestpipe.tlp.probe"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.longestpipe.tlp.probe"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "0.2.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
