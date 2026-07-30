package com.example.apnipost.features.home.data.cache

import com.example.apnipost.features.home.data.model.Category
import com.example.apnipost.features.home.data.model.Post

/**
 * Process-scoped in-memory Home / startup cache.
 * Writers: startup tasks (via AppInitializer pipeline).
 * Readers: presentation (e.g. HomeViewModel).
 */
object HomeMemoryCache {

    @Volatile
    var categories: List<Category>? = null
        private set

    @Volatile
    var posts: List<Post>? = null
        private set

    fun putCategories(value: List<Category>) {
        categories = value
    }

    fun putPosts(value: List<Post>) {
        posts = value
    }

    fun hasCategories(): Boolean = categories != null

    fun hasPosts(): Boolean = posts != null

    /** True when both categories and posts were written by startup (or refresh). */
    fun hasStartupData(): Boolean = hasCategories() && hasPosts()
}
