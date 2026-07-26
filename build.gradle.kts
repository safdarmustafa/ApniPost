// Top-level build file where you can add configuration options common to all sub-projects/modules.

plugins {

    // Android Application Plugin
    // Hindi: Android application build karne ke liye.
    alias(libs.plugins.android.application) apply false

    // Jetpack Compose Plugin
    // Hindi: Compose compiler ko enable karta hai.
    alias(libs.plugins.kotlin.compose) apply false

    // Kotlin Serialization Plugin
    alias(libs.plugins.kotlin.serialization) apply false
}