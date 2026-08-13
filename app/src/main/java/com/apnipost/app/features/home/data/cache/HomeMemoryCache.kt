package com.apnipost.app.features.home.data.cache

import com.apnipost.app.features.home.data.model.Category
import com.apnipost.app.features.home.data.model.Post

/**
 * Process-scoped in-memory Home / startup cache.
 * Writers: startup tasks (via AppInitializer pipeline) and PostsRepository.
 * Readers: presentation (e.g. HomeViewModel).
 *
 * Startup may write a small posts subset first. Once a full-catalog write lands,
 * later subset writes are ignored so they cannot clobber the authoritative feed.
 */
object HomeMemoryCache {

    @Volatile
    var categories: List<Category>? = null
        private set

    @Volatile
    var posts: List<Post>? = null
        private set

    @Volatile
    private var postsFullCatalog: Boolean = false

    fun putCategories(value: List<Category>) {
        categories = value
    }

    /**
     * @param isFullCatalog true when [value] came from an unbounded posts fetch.
     *   Subset/startup writes must pass false so they cannot overwrite a full catalog.
     */
    fun putPosts(value: List<Post>, isFullCatalog: Boolean = false) {
        if (postsFullCatalog && !isFullCatalog) {
            return
        }
        posts = value
        if (isFullCatalog) {
            postsFullCatalog = true
        }
    }

    fun hasCategories(): Boolean = categories != null

    fun hasPosts(): Boolean = posts != null

    /** True when both categories and posts were written by startup (or refresh). */
    fun hasStartupData(): Boolean = hasCategories() && hasPosts()
}
