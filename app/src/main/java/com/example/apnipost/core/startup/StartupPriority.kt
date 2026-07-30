package com.example.apnipost.core.startup

/**
 * Priority band for a [StartupTask].
 *
 * [AppInitializer] runs bands in order: CRITICAL → IMPORTANT → BACKGROUND.
 * Tasks within the same band run in parallel.
 */
enum class StartupPriority {
    /** Must succeed before the app can leave Splash (e.g. auth-critical data). */
    CRITICAL,

    /** Needed for a complete first screen; run after CRITICAL. */
    IMPORTANT,

    /** Deferred work; intended for [BackgroundStartupManager] after Home opens. */
    BACKGROUND,
}
