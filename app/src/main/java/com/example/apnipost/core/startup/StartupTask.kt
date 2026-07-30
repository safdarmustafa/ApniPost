package com.example.apnipost.core.startup

/**
 * One modular unit of application startup work.
 *
 * Register implementations with [AppInitializer.register] — do not put feature
 * logic inside [AppInitializer] itself.
 */
interface StartupTask {
    /** Execution band; see [StartupPriority]. */
    val priority: StartupPriority

    /** Performs the task. Prefer writing results into a shared startup cache. */
    suspend fun execute(): StartupResult
}
