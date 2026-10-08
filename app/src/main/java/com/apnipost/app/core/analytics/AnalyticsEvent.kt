package com.apnipost.app.core.analytics

/**
 * Typed analytics events for ApniPost.
 *
 * Each event owns its Mixpanel-facing name and property map. Feature code tracks
 * sealed instances only — never raw event strings.
 */
sealed class AnalyticsEvent {

    abstract val eventName: String

    abstract val properties: Map<String, Any?>

    data object AppOpen : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.APP_OPEN
        override val properties: Map<String, Any?> = emptyMap()
    }

    data class LoginSuccess(
        val method: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.LOGIN_SUCCESS
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.METHOD to method,
        )
    }

    data class PostViewed(
        val postId: String,
        val category: String,
        val mediaType: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.POST_VIEWED
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.POST_ID to postId,
            AnalyticsConstants.Property.CATEGORY to category,
            AnalyticsConstants.Property.MEDIA_TYPE to mediaType,
        )
    }

    data class DownloadSuccess(
        val mediaType: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.DOWNLOAD_SUCCESS
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.MEDIA_TYPE to mediaType,
        )
    }

    data class ShareSuccess(
        val mediaType: String,
        val platform: String = AnalyticsConstants.Platform.WHATSAPP,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.SHARE_SUCCESS
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.MEDIA_TYPE to mediaType,
            AnalyticsConstants.Property.PLATFORM to platform,
        )
    }

    data class PaymentInitiated(
        val planType: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.PAYMENT_INITIATED
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.PLAN_TYPE to planType,
        )
    }

    data class PaymentSuccess(
        val planType: String,
        val amount: Double,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.PAYMENT_SUCCESS
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.PLAN_TYPE to planType,
            AnalyticsConstants.Property.AMOUNT to amount,
        )
    }

    data class PaymentFailed(
        val planType: String,
        val error: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.PAYMENT_FAILED
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.PLAN_TYPE to planType,
            AnalyticsConstants.Property.ERROR to error,
        )
    }

    data object RingtonesOpened : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.RINGTONES_OPENED
        override val properties: Map<String, Any?> = emptyMap()
    }

    data class RingtonePreviewed(
        val ringtoneId: String,
        val category: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.RINGTONE_PREVIEWED
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.RINGTONE_ID to ringtoneId,
            AnalyticsConstants.Property.CATEGORY to category,
        )
    }

    /** [target] is call / notification / alarm. */
    data class RingtoneSet(
        val ringtoneId: String,
        val category: String,
        val target: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.RINGTONE_SET
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.RINGTONE_ID to ringtoneId,
            AnalyticsConstants.Property.CATEGORY to category,
            AnalyticsConstants.Property.TARGET to target,
        )
    }

    data class RingtoneRestored(
        val target: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.RINGTONE_RESTORED
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.TARGET to target,
        )
    }

    data class RingtoneShared(
        val ringtoneId: String,
        val platform: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.RINGTONE_SHARED
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.RINGTONE_ID to ringtoneId,
            AnalyticsConstants.Property.PLATFORM to platform,
        )
    }

    data class RingtoneDownloaded(
        val ringtoneId: String,
    ) : AnalyticsEvent() {
        override val eventName: String = AnalyticsConstants.Event.RINGTONE_DOWNLOADED
        override val properties: Map<String, Any?> = mapOf(
            AnalyticsConstants.Property.RINGTONE_ID to ringtoneId,
        )
    }
}
