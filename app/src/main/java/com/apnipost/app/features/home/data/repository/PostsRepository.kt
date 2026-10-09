package com.apnipost.app.features.home.data.repository

import android.util.Log
import com.apnipost.app.BuildConfig
import com.apnipost.app.core.network.SupabaseProvider
import com.apnipost.app.features.home.data.cache.HomeMemoryCache
import com.apnipost.app.features.home.data.model.Post
import com.apnipost.app.features.home.data.remote.PostDto
import com.apnipost.app.features.home.data.remote.toPost
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads posts from the Supabase `posts` table.
 * Successful fetches update [HomeMemoryCache].
 */
class PostsRepository {

    fun cachedPosts(): List<Post>? = HomeMemoryCache.posts

    suspend fun fetchPosts(limit: Int? = null): Result<List<Post>> = withContext(Dispatchers.IO) {
        runCatching {
            Log.d(TAG, "fetchPosts: BEFORE query on table='$TABLE_POSTS' limit=$limit")
            val result = SupabaseProvider.client
                .from(TABLE_POSTS)
                .select {
                    order(column = "created_at", order = Order.DESCENDING)
                    if (limit != null) {
                        limit(count = limit.toLong())
                    }
                }
            // Full-payload and per-row logs scale with the catalog; keep them out of release.
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "fetchPosts: raw response data=${result.data}")
            }
            val dtos = result.decodeList<PostDto>()
            Log.d(TAG, "fetchPosts: decoded PostDto count=${dtos.size}")
            if (BuildConfig.DEBUG) {
                dtos.forEachIndexed { index, dto ->
                    Log.d(
                        TAG,
                        "fetchPosts: dto[$index] id=${dto.id} category=${dto.category} " +
                            "mediaUrl=${dto.mediaUrl} mediaType=${dto.mediaType} " +
                            "createdAt=${dto.createdAt}",
                    )
                }
            }
            dtos.map { it.toPost() }.also { posts ->
                // limit == null ⇒ full catalog (authoritative). Limited ⇒ startup subset only.
                HomeMemoryCache.putPosts(posts, isFullCatalog = limit == null)
                Log.d(TAG, "fetchPosts: mapped Post count=${posts.size}")
            }
        }.onFailure { error ->
            Log.e(TAG, "fetchPosts: EXCEPTION ${error::class.java.simpleName}: ${error.message}", error)
        }
    }

    companion object {
        private const val TABLE_POSTS = "posts"
        private const val TAG = "ApniPost/Posts"
    }
}
