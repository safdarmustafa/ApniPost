package com.apnipost.app.features.subscription

import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.core.session.model.SubscriptionStatus
import com.apnipost.app.features.subscription.data.remote.SubscriptionStatusData
import com.apnipost.app.features.subscription.data.repository.SubscriptionRepository

/**
 * Resolves Premium access via subscription-status only.
 * Does not unlock from local session or Cashfree SDK alone.
 */
object PremiumAccessResolver {

    /**
     * Fetches subscription-status and aligns local session with the backend result.
     * ACTIVE is written only when [SubscriptionStatusData.isPremium] is true;
     * otherwise any stale ACTIVE/TRIAL cache is cleared to NONE.
     */
    suspend fun refreshFromBackend(
        sessionManager: SessionManager,
        repository: SubscriptionRepository = SubscriptionRepository(),
    ): Result<SubscriptionStatusData> {
        val session = sessionManager.currentSession()
            ?: return Result.failure(IllegalStateException("No session"))
        val phone = session.phone.trim()
        if (phone.isEmpty()) {
            return Result.failure(IllegalStateException("Missing phone"))
        }

        return repository.getSubscriptionStatus(phone).onSuccess { data ->
            val desiredStatus = if (data.isPremium) {
                SubscriptionStatus.ACTIVE
            } else {
                SubscriptionStatus.NONE
            }
            if (session.subscriptionStatus != desiredStatus) {
                sessionManager.saveSession(
                    session.copy(
                        subscriptionStatus = desiredStatus,
                        lastSyncedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    /**
     * @return true when backend reports isPremium.
     * Failures and non-premium return false (caller must send user to Subscription).
     */
    suspend fun isPremiumActive(
        sessionManager: SessionManager,
        repository: SubscriptionRepository = SubscriptionRepository(),
    ): Boolean {
        return refreshFromBackend(sessionManager, repository).getOrNull()?.isPremium == true
    }
}
