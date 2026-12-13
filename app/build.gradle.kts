import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Load API keys from local.properties (preferred for local builds) or environment variables (CI)
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun apiKey(name: String): String =
    localProps.getProperty(name)?.trim().orEmpty()
        .ifEmpty { System.getenv(name)?.trim().orEmpty() }

android {
    namespace = "com.jarvis.assistant"
    compileSdk = 34

    setProperty("archivesBaseName", "jarvis")

    defaultConfig {
        applicationId = "com.jarvis.assistant"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1) + 100
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "local")

        // Gemini / OpenWeather / Groq / Picovoice / ElevenLabs (human TTS)
        // Set in local.properties OR export as env vars / GitHub Actions secrets
        buildConfigField("String", "GEMINI_API_KEY", "\"${apiKey("GEMINI_API_KEY")}\"")
        buildConfigField("String", "OPENWEATHER_API_KEY", "\"${apiKey("OPENWEATHER_API_KEY")}\"")
        buildConfigField("String", "GROQ_API_KEY", "\"${apiKey("GROQ_API_KEY")}\"")
        buildConfigField("String", "PICOVOICE_ACCESS_KEY", "\"${apiKey("PICOVOICE_ACCESS_KEY")}\"")
        buildConfigField("String", "ELEVENLABS_API_KEY", "\"${apiKey("ELEVENLABS_API_KEY")}\"")
        // Optional: Voices → copy ID from https://elevenlabs.io/app/voice-library
        buildConfigField("String", "ELEVENLABS_VOICE_ID", "\"${apiKey("ELEVENLABS_VOICE_ID")}\"")
    }

    signingConfigs {
        create("shared") {
            storeFile = rootProject.file("keystore/jarvis-update.jks")
            storePassword = "jarvis2026"
            keyAlias = "jarvis"
            keyPassword = "jarvis2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
        }
        debug {
            // Same key for every build (local + CI) so a new APK installs over the
            // previous one instead of failing with "App not installed".
            signingConfig = signingConfigs.getByName("shared")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }
    composeOptions {
        // Compatible with Kotlin 1.9.24 (root build.gradle.kts)
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    // ONNX model assets (hey_jarvis.onnx, melspectrogram.onnx, embedding_model.onnx)
    // MUST stay uncompressed in the APK. ONNX Runtime Mobile opens these via a raw
    // AssetFileDescriptor (mmap-style read with offset/length); AAPT compresses
    // unknown binary extensions by default, which breaks that read silently inside
    // the library's own background coroutine — no crash, no log in our code, the
    // wake engine just never loads a working model while AudioRecord keeps running
    // (mic stays "hot", zero detections ever fire). This is the same bug class as
    // the well-known .tflite noCompress requirement.
    androidResources {
        noCompress += "onnx"
    }
}

dependencies {
    implementation("xyz.rementia:openwakeword:0.1.5")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-service:2.8.3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("ai.picovoice:porcupine-android:3.0.3")

    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:text-recognition:16.0.0")
    implementation("com.google.mlkit:object-detection:17.0.1")
    implementation("com.google.mlkit:face-detection:16.1.6")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    // Jetpack Compose (used by com.jarvis.ai armor suit UI)
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

// Output APK always named jarvis.apk
android.applicationVariants.configureEach {
    outputs.configureEach {
        (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
            .outputFileName = "jarvis.apk"
    }
}
