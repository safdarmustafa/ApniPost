package com.example.apnipost.features.home.data.startup

import com.example.apnipost.core.startup.AppInitializer

/**
 * Registers Home-related [com.example.apnipost.core.startup.StartupTask]s.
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
