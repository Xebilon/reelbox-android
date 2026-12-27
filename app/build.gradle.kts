import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Each GitHub build gets a higher build number, so a new APK installs over the old one.
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
// The version people see: 2.0 for a new main version, 2.1 for smaller changes, 2.1a for fixes (in version.txt)
val versionText = rootProject.file("version.txt").readText().trim()

android {
    namespace = "app.reelbox"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.reelbox"
        minSdk = 23
        targetSdk = 35
        versionCode = buildNumber
        versionName = versionText
        ndk {
            // phones, tablets and TV boxes (32-bit and 64-bit ARM)
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
    }

    // One fixed key, so every new build can be installed over the previous one.
    // Fine for a private, sideloaded app. Keep this repository private.
    signingConfigs {
        create("reelbox") {
            storeFile = file("reelbox.keystore")
            storePassword = "reelbox-sideload"
            keyAlias = "reelbox"
            keyPassword = "reelbox-sideload"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("reelbox")
        }
        debug {
            signingConfig = signingConfigs.getByName("reelbox")
        }
    }

    // The web interface lives in /web/Reelbox.html (the same file you open on a PC)
    sourceSets {
        getByName("main") {
            assets.srcDir("../web")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += listOf("**/libc++_shared.so")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val media3 = "1.9.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // FFmpeg audio decoders for ExoPlayer (Dolby AC-3 / E-AC-3, DTS, TrueHD) - built by the Jellyfin project
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")
    // VLC engine: plays AVI and anything else ExoPlayer can't
    implementation("org.videolan.android:libvlc-all:3.7.8")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    // lock-screen and headphone controls for "Sound with the screen off"
    implementation("androidx.media:media:1.7.0")
    // casting to a Chromecast (the versions Media3 1.9 itself uses)
    implementation("com.google.android.gms:play-services-cast-framework:22.1.0")
    implementation("androidx.mediarouter:mediarouter:1.8.1")
    // the QR code for "Set up from your phone"
    implementation("com.google.zxing:core:3.5.3")
    // the Android TV / Google TV home screen's Continue watching row
    implementation("androidx.tvprovider:tvprovider:1.0.0")
}
