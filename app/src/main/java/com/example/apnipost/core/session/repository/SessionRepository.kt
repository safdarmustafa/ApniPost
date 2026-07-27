package com.example.apnipost.core.session.repository

import com.example.apnipost.core.session.datastore.LocalSessionSource
import com.example.apnipost.core.session.model.UserSession
import kotlinx.coroutines.flow.Flow

/**
 * Session persistence facade over [LocalSessionSource] only.
 * No remote sync in this phase.
 */
class SessionRepository(
    private val localSessionSource: LocalSessionSource,
) {

    suspend fun saveSession(session: UserSession) {
        localSessionSource.saveSession(session)
    }

    suspend fun getSession(): UserSession? {
        return localSessionSource.getSession()
    }

    fun sessionFlow(): Flow<UserSession?> {
        return localSessionSource.sessionFlow()
    }

    suspend fun clearSession() {
        localSessionSource.clearSession()
    }

    /**
     * Updates the stored session if one exists.
     * No-op when there is no current session.
     */
    suspend fun updateSession(transform: (UserSession) -> UserSession) {
        val current = localSessionSource.getSession() ?: return
        localSessionSource.saveSession(transform(current))
    }
}
