package com.apnipost.app.features.home.data.startup

import android.util.Log
import com.apnipost.app.core.startup.StartupPriority
import com.apnipost.app.core.startup.StartupResult
import com.apnipost.app.core.startup.StartupTask
import com.apnipost.app.features.home.data.cache.HomeMemoryCache
import com.apnipost.app.features.home.data.model.Post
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
                // Subset write only; ignored if a full catalog is already cached.
                HomeMemoryCache.putPosts(posts, isFullCatalog = false)
                logStartupAudit(posts)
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
        private const val AUDIT_TAG = "APNIPOST-AUDIT"

        /** Temporary diagnostic — remove after runtime proof. Category names only. */
        private fun logStartupAudit(posts: List<Post>) {
            Log.d(AUDIT_TAG, "startupPostsCount=${posts.size}")
            val counts = posts.groupingBy { it.category }.eachCount().toSortedMap()
            if (counts.isEmpty()) {
                Log.d(AUDIT_TAG, "startupCategory=(none) count=0")
                return
            }
            counts.forEach { (category, count) ->
                Log.d(AUDIT_TAG, "startupCategory=$category count=$count")
            }
        }
    }
}
