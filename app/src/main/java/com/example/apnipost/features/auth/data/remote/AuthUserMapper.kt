package com.example.apnipost.features.auth.data.remote

import com.example.apnipost.core.session.model.SubscriptionStatus
import com.example.apnipost.core.session.model.UserSession

/**
 * Maps auth API user payloads into local [UserSession].
 * Subscriptions are not wired yet — always [SubscriptionStatus.NONE].
 */
fun AuthUserDto.toUserSession(
    lastSyncedAt: Long = System.currentTimeMillis(),
): UserSession {
    return UserSession(
        id = id,
        phone = phone,
        name = name.orEmpty(),
        profilePhoto = profile_photo,
        subscriptionStatus = SubscriptionStatus.NONE,
        subscriptionExpiry = null,
        lastSyncedAt = lastSyncedAt,
    )
}
