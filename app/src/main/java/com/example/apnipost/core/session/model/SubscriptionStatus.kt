package com.example.apnipost.core.session.model

import kotlinx.serialization.Serializable

@Serializable
enum class SubscriptionStatus {
    NONE,
    TRIAL,
    ACTIVE,
    EXPIRED,
}
