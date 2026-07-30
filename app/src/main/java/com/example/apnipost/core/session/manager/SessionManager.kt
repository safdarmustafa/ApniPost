package com.example.apnipost.core.session.manager

import com.example.apnipost.core.session.model.UserSession
import com.example.apnipost.core.session.repository.SessionRepository
import kotlinx.coroutines.flow.Flow

/**
 * Public session API. Delegates to [SessionRepository]; no direct DataStore access.
 */
class SessionManager(
    private val sessionRepository: SessionRepository,
) {

    suspend fun saveSession(session: UserSession) {
        sessionRepository.saveSession(session)
    }

    suspend fun currentSession(): UserSession? {
        return sessionRepository.getSession()
    }

    /**
     * Session resolved earlier in this process (e.g. by Splash), readable without
     * suspending so the first composition can start from the real session.
     * Null only when no session has been resolved yet.
     */
    fun currentSessionSnapshot(): UserSession? {
        return sessionRepository.sessionSnapshot()
    }

    fun sessionFlow(): Flow<UserSession?> {
        return sessionRepository.sessionFlow()
    }

    suspend fun logout() {
        sessionRepository.clearSession()
    }

    suspend fun isLoggedIn(): Boolean {
        return sessionRepository.getSession() != null
    }
}
