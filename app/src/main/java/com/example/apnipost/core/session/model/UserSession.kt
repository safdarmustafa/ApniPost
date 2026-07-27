package com.example.apnipost.core.session.model

import kotlinx.serialization.Serializable

@Serializable
data class UserSession(
    val id: Long,
    val phone: String,
    val name: String,
    val profilePhoto: String? = null,
    val subscriptionStatus: SubscriptionStatus,
    val subscriptionExpiry: Long? = null,
    val lastSyncedAt: Long,
)
