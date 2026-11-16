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
    namespace = "com.apnipost.app"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.apnipost.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 10
        versionName = "1.0.8"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "SUPABASE_URL",git
            "\"${supabaseProperty("SUPABASE_URL")}\""
        )

        buildConfigField(
            "String",
            "SUPABASE_ANON_KEY",
            "\"${supabaseProperty("SUPABASE_ANON_KEY")}\""
        )

        // Cashfree Subscriptions SDK environment: TEST or PRODUCTION
        buildConfigField(
            "String",
            "CASHFREE_ENV",
            "\"${supabaseProperty("CASHFREE_ENV").ifBlank { "TEST" }}\""
        )

        // Mixpanel project token (from local.properties / Gradle properties)
        buildConfigField(
            "String",
            "MIXPANEL_TOKEN",
            "\"${supabaseProperty("MIXPANEL_TOKEN")}\""
        )

        // Meta App Events credentials (placeholders until real values are supplied)
        val metaAppId = supabaseProperty("META_APP_ID").ifBlank { "PLACEHOLDER_APP_ID" }
        val metaClientToken = supabaseProperty("META_CLIENT_TOKEN").ifBlank { "PLACEHOLDER_CLIENT_TOKEN" }
        buildConfigField("String", "META_APP_ID", "\"$metaAppId\"")
        buildConfigField("String", "META_CLIENT_TOKEN", "\"$metaClientToken\"")
        resValue("string", "facebook_app_id", metaAppId)
        resValue("string", "facebook_client_token", metaClientToken)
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

        // Required for defaultConfig resValue (facebook_app_id / facebook_client_token).
        resValues = true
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
    implementation(libs.androidx.appcompat)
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
    implementation(libs.coil.gif)

    // Media3 — Home feed playback + branded video/GIF export overlay.
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    // Shared on-disk cache: feed playback and branded export download each video once
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.database)
    implementation(libs.glide.gifdecoder)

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

    // Cashfree Subscriptions Android SDK
    implementation(libs.cashfree.pg.api)

    // Mixpanel — used only by MixpanelProvider (never from feature code)
    implementation(libs.mixpanel.android)

    // Meta App Events — used only by MetaProvider (never from feature code)
    implementation(libs.facebook.core)

    // Extended Material icons for Premium UI
    implementation(libs.androidx.compose.material.icons.extended)

    // Testing
    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}