package com.example.apnipost.features.home.data.startup

import com.example.apnipost.core.startup.StartupPriority
import com.example.apnipost.core.startup.StartupResult
import com.example.apnipost.core.startup.StartupTask
import com.example.apnipost.features.home.data.cache.HomeMemoryCache
import com.example.apnipost.features.home.data.repository.PostsRepository

/**
 * Startup task: fetch posts and store them in [HomeMemoryCache].
 */
class PostsStartupTask(
    private val repository: PostsRepository = PostsRepository(),
) : StartupTask {

    override val priority: StartupPriority = StartupPriority.IMPORTANT

    override suspend fun execute(): StartupResult {
        return repository.fetchPosts().fold(
            onSuccess = { posts ->
                HomeMemoryCache.putPosts(posts)
                StartupResult.Success
            },
            onFailure = { error ->
                StartupResult.Failure(
                    reason = error.message ?: "Failed to load posts",
                    cause = error,
                )
            },
        )
    }
}
