package com.example.apnipost.core.session.cache

import com.example.apnipost.core.session.model.UserSession

/**
 * Last known [UserSession], kept in memory so it can be read synchronously.
 *
 * DataStore can only be observed asynchronously, so the first composition of a
 * session-aware screen would otherwise have to start from `null` and correct
 * itself one frame later. Splash already resolves the session before it
 * navigates; this holder makes that result reusable instead of throwing it away.
 *
 * Written by every session read, write and flow emission, so it can never drift
 * from DataStore. It is a cache of the source of truth, not the source itself.
 */
internal object SessionSnapshot {

    @Volatile
    private var session: UserSession? = null

    fun current(): UserSession? = session

    fun update(session: UserSession?) {
        this.session = session
    }
}
