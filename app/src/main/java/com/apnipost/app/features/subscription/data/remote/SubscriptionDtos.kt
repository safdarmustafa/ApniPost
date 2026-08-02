package com.apnipost.app.features.subscription.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class CreateSubscriptionRequest(
    val phone: String,
)

@Serializable
data class CreateSubscriptionData(
    val subscription_id: String? = null,
    val subscription_session_id: String? = null,
    val alreadyExists: Boolean = false,
    val status: String? = null,
)

@Serializable
data class SubscriptionStatusRequest(
    val phone: String,
)

@Serializable
data class SubscriptionStatusData(
    val isPremium: Boolean = false,
    val status: String? = null,
    val plan_type: String? = null,
    val start_date: String? = null,
    val end_date: String? = null,
    val next_billing_date: String? = null,
    val autopay_enabled: Boolean = false,
)

@Serializable
data class CancelSubscriptionRequest(
    val phone: String,
)

@Serializable
data class CancelSubscriptionData(
    val alreadyCancelled: Boolean = false,
    val alreadyCancelling: Boolean = false,
)
