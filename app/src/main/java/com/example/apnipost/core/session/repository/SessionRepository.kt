package com.example.apnipost.core.session.repository

import com.example.apnipost.core.session.cache.SessionSnapshot
import com.example.apnipost.core.session.datastore.LocalSessionSource
import com.example.apnipost.core.session.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

/**
 * Session persistence facade over [LocalSessionSource] only.
 * No remote sync in this phase.
 *
 * Every path in and out of DataStore writes through to [SessionSnapshot] so a
 * synchronous read of the current session is always available.
 */
class SessionRepository(
    private val localSessionSource: LocalSessionSource,
) {

    suspend fun saveSession(session: UserSession) {
        localSessionSource.saveSession(session)
        SessionSnapshot.update(session)
    }

    suspend fun getSession(): UserSession? {
        return localSessionSource.getSession().also(SessionSnapshot::update)
    }

    /** Last known session, readable without suspending. Null until one is resolved. */
    fun sessionSnapshot(): UserSession? = SessionSnapshot.current()

    fun sessionFlow(): Flow<UserSession?> {
        return localSessionSource.sessionFlow().onEach(SessionSnapshot::update)
    }

    suspend fun clearSession() {
        localSessionSource.clearSession()
        SessionSnapshot.update(null)
    }

    /**
     * Updates the stored session if one exists.
     * No-op when there is no current session.
     */
    suspend fun updateSession(transform: (UserSession) -> UserSession) {
        val current = localSessionSource.getSession() ?: return
        val updated = transform(current)
        localSessionSource.saveSession(updated)
        SessionSnapshot.update(updated)
    }
}
