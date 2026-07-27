package com.example.apnipost.core.session.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.apnipost.core.session.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "apnipost_session",
)

/**
 * Local persistence for a single [UserSession] as JSON in Preferences DataStore.
 * No business logic — save / read / clear only.
 */
class LocalSessionSource(
    private val context: Context,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
) {

    suspend fun saveSession(session: UserSession) {
        val encoded = json.encodeToString(UserSession.serializer(), session)
        context.sessionDataStore.edit { preferences ->
            preferences[KEY_USER_SESSION] = encoded
        }
    }

    suspend fun getSession(): UserSession? {
        val encoded = context.sessionDataStore.data.first()[KEY_USER_SESSION] ?: return null
        return json.decodeFromString(UserSession.serializer(), encoded)
    }

    suspend fun clearSession() {
        context.sessionDataStore.edit { preferences ->
            preferences.remove(KEY_USER_SESSION)
        }
    }

    fun sessionFlow(): Flow<UserSession?> {
        return context.sessionDataStore.data.map { preferences ->
            val encoded = preferences[KEY_USER_SESSION] ?: return@map null
            json.decodeFromString(UserSession.serializer(), encoded)
        }
    }

    companion object {
        private val KEY_USER_SESSION = stringPreferencesKey("USER_SESSION")
    }
}
