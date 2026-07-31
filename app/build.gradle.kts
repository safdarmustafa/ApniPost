import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// local.properties is not exposed via project.findProperty(); load it explicitly
// so BuildConfig gets SUPABASE_URL / SUPABASE_ANON_KEY used by SupabaseProvider.
val localProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use { load(it) }
    }
}

fun supabaseProperty(name: String): String {
    val raw = (project.findProperty(name) as String?)
        ?: localProperties.getProperty(name)
        ?: ""
    return raw
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
}

android {
    namespace = "com.example.apnipost"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.apnipost"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "SUPABASE_URL",
            "\"${supabaseProperty("SUPABASE_URL")}\""
        )

        buildConfigField(
            "String",
            "SUPABASE_ANON_KEY",
            "\"${supabaseProperty("SUPABASE_ANON_KEY")}\""
        )
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true

        // Hindi: BuildConfig constants generate karega.
        buildConfig = true
    }
}

dependencies {

    // Compose BOM
    // Hindi: Compose ki sabhi libraries ki same version maintain karta hai.
    implementation(platform(libs.androidx.compose.bom))

    // Compose UI
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)

    // AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Navigation
    // Hindi: Screen navigation ke liye.
    implementation(libs.androidx.navigation.compose)

    // ViewModel
    // Hindi: UI state manage karne ke liye.
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // DataStore
    // Hindi: Local preferences aur session save karne ke liye.
    implementation(libs.androidx.datastore)

    // Chrome Custom Tabs (official website links)
    implementation(libs.androidx.browser)

    // Coil
    // Hindi: Images load karne ke liye (compose + HTTPS network fetcher).
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Coroutines
    // Hindi: Async operations ke liye.
    implementation(libs.kotlinx.coroutines.android)

    // Kotlin Serialization
    // Hindi: JSON parsing ke liye.
    implementation(libs.kotlinx.serialization.json)

    // =========================
    // Supabase
    // =========================

    // Core Client
    implementation(libs.supabase.core)

    // Database (PostgREST)
    implementation(libs.supabase.postgrest)

    // Edge Functions
    implementation(libs.supabase.functions)

    // HTTP Client
    implementation(libs.ktor.client.okhttp)

    // Testing
    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}