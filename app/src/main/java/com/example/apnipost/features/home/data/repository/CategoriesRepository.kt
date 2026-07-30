package com.example.apnipost.features.home.data.repository

import com.example.apnipost.core.network.SupabaseProvider
import com.example.apnipost.features.home.data.cache.HomeMemoryCache
import com.example.apnipost.features.home.data.model.Category
import com.example.apnipost.features.home.data.remote.CategoryDto
import com.example.apnipost.features.home.data.remote.toCategory
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads categories from the Supabase `categories` table.
 * Successful fetches update [HomeMemoryCache].
 */
class CategoriesRepository {

    fun cachedCategories(): List<Category>? = HomeMemoryCache.categories

    suspend fun fetchCategories(): Result<List<Category>> = withContext(Dispatchers.IO) {
        runCatching {
            SupabaseProvider.client
                .from(TABLE_CATEGORIES)
                .select {
                    order(column = "display_order", order = Order.ASCENDING)
                }
                .decodeList<CategoryDto>()
                .map { it.toCategory() }
                .also { HomeMemoryCache.putCategories(it) }
        }
    }

    companion object {
        private const val TABLE_CATEGORIES = "categories"
    }
}
