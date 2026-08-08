package com.apnipost.app.features.home.data.startup

import com.apnipost.app.core.startup.StartupPriority
import com.apnipost.app.core.startup.StartupResult
import com.apnipost.app.core.startup.StartupTask
import com.apnipost.app.features.home.data.cache.HomeMemoryCache
import com.apnipost.app.features.home.data.repository.PostsRepository

/**
 * Startup task: fetch posts and store them in [HomeMemoryCache].
 */
class PostsStartupTask(
    private val repository: PostsRepository = PostsRepository(),
) : StartupTask {

    override val priority: StartupPriority = StartupPriority.CRITICAL

    override suspend fun execute(): StartupResult {
        return repository.fetchPosts(limit = STARTUP_POSTS_LIMIT).fold(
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

    companion object {
        private const val STARTUP_POSTS_LIMIT = 20
    }
}
