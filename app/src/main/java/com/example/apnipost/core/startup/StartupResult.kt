package com.example.apnipost.core.startup

/**
 * Outcome of [AppInitializer.initialize].
 */
sealed class StartupResult {
    data object Success : StartupResult()

    data class Failure(
        val reason: String,
        val cause: Throwable? = null,
    ) : StartupResult()
}
