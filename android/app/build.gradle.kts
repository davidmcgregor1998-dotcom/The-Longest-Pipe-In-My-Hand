plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.longestpipe.tlp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.longestpipe.tlp"
        // Jelly Star ships Android 13 (API 33). minSdk 26 keeps adaptive icons and
        // LauncherApps profiles simple; targetSdk 34 only changes behaviour on Android 14+.
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    // The prototype is owned by the design track and is packaged as-is, never copied
    // or edited here. Android-owned assets live under src/main/assets/tlp/.
    val prototypeDir = file("$rootDir/../prototype")
    require(prototypeDir.resolve("first-metre/home-v04.html").isFile) {
        "prototype/first-metre/home-v04.html not found at $prototypeDir — the launcher has nothing to show."
    }
    sourceSets.getByName("main") {
        assets.srcDirs("src/main/assets", prototypeDir)
    }
    androidResources {
        // aapt's defaults, plus files that live in prototype/ for people, not the phone:
        // the design track's source ZIP, standalone copy, desktop layout editors, notes,
        // and the retired classic pipe / First Metre pages (both named index.html).
        ignoreAssetsPattern =
            "!.svn:!.git:!.ds_store:!*.scc:.*:<dir>_*:!CVS:!thumbs.db:!picasa.ini:!*~:!*.zip:!standalone.html:!editor.html:!editor-v04.html:!*.md:!index.html"
    }

    // CI restores a fixed test key here (from a repo secret, never committed) so new
    // builds install over old ones. Without it, the standard throwaway debug key is used.
    val testKeystore = file("tlp-debug.keystore")
    if (testKeystore.isFile) {
        signingConfigs.getByName("debug") {
            storeFile = testKeystore
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        // Report, don't block, while the shell is a sketch.
        abortOnError = false
        htmlReport = true
    }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.core:core:1.13.1") // FileProvider for sharing recordings

    testImplementation("junit:junit:4.13.2")
    // Real org.json for JVM tests (android.jar only ships stubs).
    testImplementation("org.json:json:20240303")
}
