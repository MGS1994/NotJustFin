plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.notjustfin.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.notjustfin.android"
        minSdk = 26
        targetSdk = 35
        val ciVersionName = (
            (project.findProperty("notjustfinVersionName") as? String)
                ?: (project.findProperty("reelfinVersionName") as? String)
            )?.takeIf { it.isNotBlank() } ?: "0.3.0"
        val ciVersionCode = (
            (project.findProperty("notjustfinVersionCode") as? String)
                ?: (project.findProperty("reelfinVersionCode") as? String)
            )?.toIntOrNull() ?: 300
        versionCode = ciVersionCode
        versionName = ciVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        val traktCid = ((project.findProperty("traktClientId") as? String) ?: System.getenv("TRAKT_CLIENT_ID")).orEmpty()
            .replace("\"", "\\\"")
        val traktSecret = ((project.findProperty("traktClientSecret") as? String) ?: System.getenv("TRAKT_CLIENT_SECRET")).orEmpty()
            .replace("\"", "\\\"")
        val simklCid = ((project.findProperty("simklClientId") as? String) ?: System.getenv("SIMKL_CLIENT_ID")).orEmpty()
            .replace("\"", "\\\"")
        buildConfigField("String", "TRAKT_CLIENT_ID", "\"$traktCid\"")
        buildConfigField("String", "TRAKT_CLIENT_SECRET", "\"$traktSecret\"")
        buildConfigField("String", "SIMKL_CLIENT_ID", "\"$simklCid\"")
        // Keep single universal APK lean (~35-42 MB) for 100% safe upgrades on real Android & Android TV devices
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    val ciKeystorePath = (System.getenv("NOTJUSTFIN_KEYSTORE_PATH") ?: System.getenv("REELFIN_KEYSTORE_PATH"))
        ?.takeIf { it.isNotBlank() }
    val ciKeystorePassword = (System.getenv("NOTJUSTFIN_KEYSTORE_PASSWORD") ?: System.getenv("REELFIN_KEYSTORE_PASSWORD"))
        ?.takeIf { it.isNotBlank() }
    val ciKeyAlias = (System.getenv("NOTJUSTFIN_KEY_ALIAS") ?: System.getenv("REELFIN_KEY_ALIAS"))
        ?.takeIf { it.isNotBlank() }
    val ciKeyPassword = (System.getenv("NOTJUSTFIN_KEY_PASSWORD") ?: System.getenv("REELFIN_KEY_PASSWORD"))
        ?.takeIf { it.isNotBlank() }
    val hasExplicitReleaseSigning = ciKeystorePath != null &&
        file(ciKeystorePath).exists() &&
        ciKeystorePassword != null &&
        ciKeyAlias != null &&
        ciKeyPassword != null

    signingConfigs {
        if (hasExplicitReleaseSigning) {
            create("release") {
                storeFile = file(ciKeystorePath!!)
                storePassword = ciKeystorePassword
                keyAlias = ciKeyAlias
                keyPassword = ciKeyPassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasExplicitReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/versions/**"
            excludes += "/META-INF/BCKEY.*"
            excludes += "/META-INF/BC1024KE.*"
            excludes += "/META-INF/BC2048KE.*"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
        }
        jniLibs {
            pickFirsts += "**/libc++_shared.so"
        }
    }
}

configurations.all {
    exclude(group = "org.bouncycastle", module = "bcprov-jdk18on")
    exclude(group = "org.bouncycastle", module = "bcprov-jdk15on")
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Encrypted persistent session storage
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Media3 ExoPlayer 1.6.1 + OkHttp DataSource + HLS + DASH + Official Jellyfin FFmpeg All-Codec Decoder
    val media3Version = "1.6.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.6.1+2")

    // Embedded universal libmpv engine (FFmpeg + libplacebo HDR/DV tone-mapping + libass ASS/SSA)
    implementation("dev.jdtech.mpv:libmpv:0.5.1")

    // Jellyfin + Networking + JSON
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Native SMB2/SMB3 Network Share Streaming (pure Java 8 bcprov-jdk15to18 for Android D8 compatibility)
    implementation("com.hierynomus:smbj:0.14.0") {
        exclude(group = "org.bouncycastle", module = "bcprov-jdk18on")
    }
    implementation("org.bouncycastle:bcprov-jdk15to18:1.78.1")
    implementation("org.slf4j:slf4j-nop:2.0.9")

    // High-performance image loading & disk/memory caching
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Android TV & Google TV Play Next / Watch Next home screen channel provider
    implementation("androidx.tvprovider:tvprovider:1.0.0")

    // Unified MediaStyle lock-screen notifications (ExoPlayer + Built-in MPV) & Google Cast / Chromecast
    implementation("androidx.media:media:1.7.0")
    implementation("com.google.android.gms:play-services-cast-framework:22.1.0")
    implementation("androidx.mediarouter:mediarouter:1.8.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
