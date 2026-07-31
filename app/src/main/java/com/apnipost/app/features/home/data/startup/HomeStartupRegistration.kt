package com.apnipost.app.features.home.data.startup

import com.apnipost.app.core.startup.AppInitializer

/**
 * Registers Home-related [com.apnipost.app.core.startup.StartupTask]s.
 * Kept outside [AppInitializer] so the core pipeline stays feature-agnostic.
 */
object HomeStartupRegistration {

    @Volatile
    private var installed: Boolean = false

    fun install() {
        if (installed) return
        synchronized(this) {
            if (installed) return
            AppInitializer.register(
                listOf(
                    CategoriesStartupTask(),
                    PostsStartupTask(),
                ),
            )
            installed = true
        }
    }
}
