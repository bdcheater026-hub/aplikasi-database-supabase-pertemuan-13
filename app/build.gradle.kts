import java.util.Properties

plugins {
    alias(libs.plugins.android.application)   // plugin aplikasi Android
    alias(libs.plugins.kotlin.compose)        // plugin Jetpack Compose (tampilan)
    alias(libs.plugins.kotlin.serialization)  // plugin konversi JSON <-> object Kotlin
}

// Baca konfigurasi rahasia lokal dari local.properties (tidak di-push ke GitHub sesuai Slide 5)
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val apiBaseUrl: String = localProps
    .getProperty("API_BASE_URL", "https://api-tugas-kuliah-028.rafli-tugas.workers.dev/")
    .trim()
    .removeSurrounding("\"")
    .let { if (it.endsWith("/")) it else "$it/" }

android {
    namespace = "com.example.aplikasidatabasesupabasa028"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.aplikasidatabasesupabasa028"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Ekspos API_BASE_URL dari local.properties ke BuildConfig.API_BASE_URL
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }

    buildTypes {
        release {
            // R8 Code Obfuscation & Resource Shrinking untuk build Release (Slide 15)
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // ----- Tampilan (Jetpack Compose) -----
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)

    // ----- ViewModel & Coroutines -----
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    // ----- Networking: Retrofit + OkHttp Interceptor/Authenticator + Serialization -----
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.core)
    implementation(libs.kotlinx.serialization.json)

    // ----- Keamanan: EncryptedSharedPreferences AES-256 + Android Keystore (Slide 12-13) -----
    implementation(libs.androidx.security.crypto)

    // ----- DataStore Preferences (pengaturan non-sensitif) -----
    implementation(libs.androidx.datastore.preferences)

    // ----- Testing -----
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
