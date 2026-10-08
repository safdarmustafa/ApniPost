package com.apnipost.app.core.analytics

/**
 * Canonical analytics string constants.
 *
 * Providers map [AnalyticsEvent] → these names. Feature code must never invent
 * raw event/property strings — use the sealed [AnalyticsEvent] hierarchy.
 */
object AnalyticsConstants {

    object Event {
        const val APP_OPEN = "app_open"
        const val LOGIN_SUCCESS = "login_success"
        const val POST_VIEWED = "post_viewed"
        const val DOWNLOAD_SUCCESS = "download_success"
        const val SHARE_SUCCESS = "share_success"
        const val PAYMENT_INITIATED = "payment_initiated"
        const val PAYMENT_SUCCESS = "payment_success"
        const val PAYMENT_FAILED = "payment_failed"
        const val RINGTONES_OPENED = "ringtones_opened"
        const val RINGTONE_PREVIEWED = "ringtone_previewed"
        const val RINGTONE_SET = "ringtone_set"
        const val RINGTONE_RESTORED = "ringtone_restored"
        const val RINGTONE_SHARED = "ringtone_shared"
        const val RINGTONE_DOWNLOADED = "ringtone_downloaded"
    }

    object Property {
        const val METHOD = "method"
        const val POST_ID = "post_id"
        const val CATEGORY = "category"
        const val MEDIA_TYPE = "media_type"
        const val PLATFORM = "platform"
        const val PLAN_TYPE = "plan_type"
        const val AMOUNT = "amount"
        const val ERROR = "error"
        const val RINGTONE_ID = "ringtone_id"
        const val TARGET = "target"
    }

    object Method {
        const val GOOGLE = "google"
        const val PHONE = "phone"
    }

    object Platform {
        const val WHATSAPP = "whatsapp"
        const val OTHER = "other"
    }
}
