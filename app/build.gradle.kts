plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.edname.sendvis"
    // OkHttp 5.5 and Compose BOM 2026.12 need compileSdk >= 37.1.
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.edname.sendvis" // never change: F-Droid and installed apps depend on it
        minSdk = 26 // java.util.Base64, adaptive icons
        targetSdk = 36 // 37 not tested yet
        // Release: bump both, add fastlane/metadata/android/en-US/changelogs/<versionCode>.txt, tag vX.Y.Z.
        versionCode = 3
        versionName = "0.1.2"
    }

    buildTypes {
        release {
            // Reproducible builds: do not embed git state (META-INF/version-control-info.textproto).
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // F-Droid: no Google-encrypted dependency metadata blob in the APK/AAB.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true // BuildConfig.VERSION_NAME in the settings dialog
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.okhttp)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.org.json) // org.json is part of Android, but not of the JVM used by unit tests
}

// Live test against a real server, off by default (docs/testing.md):
// ./gradlew testDebugUnitTest --rerun --tests '*SendClientLiveTest*' -Psendvis.liveTest=https://send.vis.ee
tasks.withType<Test>().configureEach {
    listOf("sendvis.liveTest", "sendvis.liveMulti", "sendvis.liveExpire", "sendvis.liveDownloads", "sendvis.liveDelete")
        .forEach { key -> (project.findProperty(key) as String?)?.let { systemProperty(key, it) } }
    testLogging { showStandardStreams = true }
}
