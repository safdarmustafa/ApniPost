package com.apnipost.app.features.ringtones.data.repository

import android.util.Log
import com.apnipost.app.core.network.SupabaseProvider
import com.apnipost.app.features.ringtones.data.model.Ringtone
import com.apnipost.app.features.ringtones.data.remote.RingtoneDto
import com.apnipost.app.features.ringtones.data.remote.toRingtone
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads ringtones from the Supabase `ringtones` table, newest first.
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

    companion object {
        private const val TABLE_RINGTONES = "ringtones"
        private const val TAG = "ApniPost/Ringtones"
    }
}
