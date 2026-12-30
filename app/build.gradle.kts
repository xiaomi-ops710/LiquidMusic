plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.amiami.liquidmusic"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.amiami.liquidmusic"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-alpha01"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            all {
                it.testLogging {
                    events("started", "passed", "skipped", "failed")
                    showStandardStreams = true
                }
            }
        }
    }

    androidResources {
        // Exclude Apple CoreGlyphs-derived static SFCompose symbol archives from glasmio-icons.
        // Runtime icon resolution is handled exclusively by LiquidMusicIconResolver.
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~:*.sfc"
        localeFilters += listOf("ja", "en")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
            // Exclude Rune native scene library (35.91 MB), only referenced by unused LiquidView.
            // Compose optical glass keeps libglasmio_liquid_menu_sdf.so & libliquiddroid_optics.so.
            excludes += setOf(
                "**/libliquiddroid_glass.so",
            )
        }
        resources {
            excludes += setOf(
                "META-INF/INDEX.LIST",
                "META-INF/io.netty.versions.properties",
                "google/protobuf/descriptor.proto",
                "DebugProbesKt.bin",
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    val roomVersion = "2.8.5"
    val okHttpVersion = "5.1.0"
    val coroutinesVersion = "1.10.2"
    val media3Version = "1.11.2"
    val mediaRouterVersion = "1.9.1"

    implementation(liquiddroid.compose)

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.16.0")

    // Coroutines & Serialization (Apache-2.0)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:$coroutinesVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")

    // Persistence: Room + DataStore (Apache-2.0)
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
    implementation("androidx.datastore:datastore-preferences:1.2.1")

    // Networking: OkHttp (Apache-2.0)
    implementation("com.squareup.okhttp3:okhttp:$okHttpVersion")

    // Media3 Native Audio Playback & Caching (Apache-2.0)
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.media3:media3-database:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")

    // System Output Switcher (Apache-2.0)
    implementation("androidx.mediarouter:mediarouter:$mediaRouterVersion")

    // YouTube Fallback Extraction: NewPipeExtractor (GPL-3.0-or-later)
    // Isolated behind YouTubeStreamResolver / YouTubeSearchProvider so it remains swappable.
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")

    // Unit testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:$coroutinesVersion")
    testImplementation("com.squareup.okhttp3:mockwebserver:$okHttpVersion")
    testImplementation("androidx.room:room-testing:$roomVersion")
    testImplementation("androidx.sqlite:sqlite-bundled-jvm:2.7.1")
}
