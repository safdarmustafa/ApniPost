package com.example.apnipost.features.home.data.startup

import com.example.apnipost.core.startup.StartupPriority
import com.example.apnipost.core.startup.StartupResult
import com.example.apnipost.core.startup.StartupTask
import com.example.apnipost.features.home.data.cache.HomeMemoryCache
import com.example.apnipost.features.home.data.repository.CategoriesRepository

/**
 * Startup task: fetch categories and store them in [HomeMemoryCache].
 */
class CategoriesStartupTask(
    private val repository: CategoriesRepository = CategoriesRepository(),
) : StartupTask {

    override val priority: StartupPriority = StartupPriority.CRITICAL

    override suspend fun execute(): StartupResult {
        return repository.fetchCategories().fold(
            onSuccess = { categories ->
                HomeMemoryCache.putCategories(categories)
                StartupResult.Success
            },
            onFailure = { error ->
                StartupResult.Failure(
                    reason = error.message ?: "Failed to load categories",
                    cause = error,
                )
            },
        )
    }
}
