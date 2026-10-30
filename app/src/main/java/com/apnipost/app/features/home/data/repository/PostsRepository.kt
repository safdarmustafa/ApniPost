package com.apnipost.app.features.home.data.repository

import android.util.Log
import com.apnipost.app.core.network.SupabaseProvider
import com.apnipost.app.features.home.data.cache.HomeMemoryCache
import com.apnipost.app.features.home.data.model.Post
import com.apnipost.app.features.home.data.remote.PostDto
import com.apnipost.app.features.home.data.remote.toPost
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Reads posts from the Supabase `posts` table.
 * Successful fetches update [HomeMemoryCache].
 */
class PostsRepository {

    fun cachedPosts(): List<Post>? = HomeMemoryCache.posts

    /** Startup-only fetch (limited); replaces cache only when not already full. */
    suspend fun fetchPosts(limit: Int? = null): Result<List<Post>> = withContext(Dispatchers.IO) {
        retrying(TAG, "fetchPosts") {
            SupabaseProvider.client
                .from(TABLE_POSTS)
                .select {
                    order(column = "created_at", order = Order.DESCENDING)
                    if (limit != null) limit(count = limit.toLong())
                }
                .decodeList<PostDto>()
                .map { it.toPost() }
                .also { posts ->
                    HomeMemoryCache.putPosts(posts, isFullCatalog = limit == null)
                    Log.d(TAG, "fetchPosts: count=${posts.size} limit=$limit")
                }
        }
    }

    /**
     * Pagination fetch: [pageSize] posts starting at [offset], ordered newest-first.
     * Does NOT update HomeMemoryCache — caller manages the paginated list.
     */
    suspend fun fetchPostsPage(offset: Int, pageSize: Int): Result<List<Post>> =
        withContext(Dispatchers.IO) {
            retrying(TAG, "fetchPostsPage(offset=$offset)") {
                SupabaseProvider.client
                    .from(TABLE_POSTS)
                    .select {
                        order(column = "created_at", order = Order.DESCENDING)
                        limit(count = pageSize.toLong())
                        range(from = offset.toLong(), to = (offset + pageSize - 1).toLong())
                    }
                    .decodeList<PostDto>()
                    .map { it.toPost() }
                    .also { Log.d(TAG, "fetchPostsPage: offset=$offset size=${it.size}") }
            }
        }

    companion object {
        private const val TABLE_POSTS = "posts"
        private const val TAG = "ApniPost/Posts"

        private suspend fun <T> retrying(tag: String, op: String, block: suspend () -> T): Result<T> {
            var lastError: Throwable? = null
            repeat(3) { attempt ->
                if (attempt > 0) delay(1_000L * attempt)
                runCatching { block() }
                    .onSuccess { return Result.success(it) }
                    .onFailure { error ->
                        lastError = error
                        Log.w(tag, "$op attempt ${attempt + 1} failed: ${error.message}")
                    }
            }
            Log.e(tag, "$op failed after 3 attempts", lastError)
            return Result.failure(lastError!!)
        }
    }
}
