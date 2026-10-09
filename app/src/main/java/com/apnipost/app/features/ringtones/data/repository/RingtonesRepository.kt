package com.apnipost.app.features.ringtones.data.repository

import android.util.Log
import com.apnipost.app.core.network.SupabaseProvider
import com.apnipost.app.features.ringtones.data.model.Ringtone
import com.apnipost.app.features.ringtones.data.model.RingtoneCategory
import com.apnipost.app.features.ringtones.data.remote.RingtoneCategoryDto
import com.apnipost.app.features.ringtones.data.remote.RingtoneDto
import com.apnipost.app.features.ringtones.data.remote.toRingtone
import com.apnipost.app.features.ringtones.data.remote.toRingtoneCategory
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads ringtones from the Supabase `ringtones` table, newest first, and the
 * chip categories from `ringtone_categories` in admin-set order.
 * Audio files themselves live on R2; only their URLs are stored here.
 */
class RingtonesRepository {

    suspend fun fetchRingtones(): Result<List<Ringtone>> = withContext(Dispatchers.IO) {
        runCatching {
            SupabaseProvider.client
                .from(TABLE_RINGTONES)
                .select {
                    order(column = "created_at", order = Order.DESCENDING)
                }
                .decodeList<RingtoneDto>()
                .map { it.toRingtone() }
                .also { Log.d(TAG, "fetchRingtones: count=${it.size}") }
        }.onFailure { error ->
            Log.e(TAG, "fetchRingtones: ${error::class.java.simpleName}: ${error.message}", error)
        }
    }

    suspend fun fetchCategories(): Result<List<RingtoneCategory>> = withContext(Dispatchers.IO) {
        runCatching {
            SupabaseProvider.client
                .from(TABLE_RINGTONE_CATEGORIES)
                .select(columns = Columns.list("name", "hindi_name", "display_order")) {
                    order(column = "display_order", order = Order.ASCENDING)
                }
                .decodeList<RingtoneCategoryDto>()
                .map { it.toRingtoneCategory() }
                .also { Log.d(TAG, "fetchCategories: count=${it.size}") }
        }.onFailure { error ->
            Log.e(TAG, "fetchCategories: ${error::class.java.simpleName}: ${error.message}", error)
        }
    }

    companion object {
        private const val TABLE_RINGTONES = "ringtones"
        private const val TABLE_RINGTONE_CATEGORIES = "ringtone_categories"
        private const val TAG = "ApniPost/Ringtones"
    }
}
