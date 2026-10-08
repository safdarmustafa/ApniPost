package com.apnipost.app.core.analytics.providers

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsProvider
import com.apnipost.app.core.constants.AppConfig
import com.facebook.FacebookSdk
import com.facebook.appevents.AppEventsConstants
import com.facebook.appevents.AppEventsLogger
import java.math.BigDecimal
import java.util.Currency

/**
 * Meta App Events implementation of [AnalyticsProvider].
 *
 * Sole place in the app that may touch the Meta / Facebook SDK.
 * Forwards only high-value standard events; Mixpanel-only events are ignored.
 */
class MetaProvider : AnalyticsProvider {

    private var logger: AppEventsLogger? = null

    override fun initialize(context: Context) {
        if (logger != null) return

        val appId = AppConfig.metaAppId.trim()
        val clientToken = AppConfig.metaClientToken.trim()
        if (!isUsableCredential(appId) || !isUsableCredential(clientToken)) {
            Log.d(
                TAG,
                "Meta credentials missing/placeholder; MetaProvider disabled",
            )
            return
        }

        runCatching {
            val appContext = context.applicationContext
            FacebookSdk.setApplicationId(appId)
            FacebookSdk.setClientToken(clientToken)
            FacebookSdk.setAutoInitEnabled(true)
            FacebookSdk.fullyInitialize()

            val application = appContext as? Application
            if (application != null) {
                AppEventsLogger.activateApp(application)
            }
            logger = AppEventsLogger.newLogger(appContext)
            Log.i(TAG, "Meta App Events initialized")
        }.onFailure { error ->
            logger = null
            Log.e(TAG, "Meta SDK initialization failed; provider disabled", error)
        }
    }

    override fun track(event: AnalyticsEvent) {
        val appEvents = logger ?: return
        when (event) {
            is AnalyticsEvent.LoginSuccess -> {
                // Meta Standard Event: Login
                try {
                    appEvents.logEvent(META_EVENT_LOGIN)
                    appEvents.flush()
                } catch (_: Exception) {
                }
            }
            is AnalyticsEvent.PostViewed -> {
                val params = Bundle().apply {
                    putString(AppEventsConstants.EVENT_PARAM_CONTENT_ID, event.postId)
                    putString(AppEventsConstants.EVENT_PARAM_CONTENT_TYPE, event.mediaType)
                    putString(META_PARAM_CATEGORY, event.category)
                }
                try {
                    appEvents.logEvent(AppEventsConstants.EVENT_NAME_VIEWED_CONTENT, params)
                    appEvents.flush()
                } catch (_: Exception) {
                }
            }
            is AnalyticsEvent.PaymentInitiated -> {
                val params = Bundle().apply {
                    putString(AppEventsConstants.EVENT_PARAM_CURRENCY, META_CURRENCY_INR)
                }
                try {
                    appEvents.logEvent(
                        AppEventsConstants.EVENT_NAME_INITIATED_CHECKOUT,
                        DEFAULT_CHECKOUT_VALUE,
                        params,
                    )
                    appEvents.flush()
                } catch (_: Exception) {
                }
            }
            is AnalyticsEvent.PaymentSuccess -> {
                val params = Bundle().apply {
                    putString(AppEventsConstants.EVENT_PARAM_CURRENCY, META_CURRENCY_INR)
                }
                // Prefer dedicated purchase API (Meta Standard Event: Purchase)
                try {
                    appEvents.logPurchase(
                        BigDecimal.valueOf(event.amount),
                        Currency.getInstance(META_CURRENCY_INR),
                        params,
                    )
                    appEvents.flush()
                } catch (_: Exception) {
                }
            }
            // Mixpanel-only — intentionally not forwarded to Meta
            is AnalyticsEvent.AppOpen,
            is AnalyticsEvent.DownloadSuccess,
            is AnalyticsEvent.ShareSuccess,
            is AnalyticsEvent.PaymentFailed,
            is AnalyticsEvent.RingtonesOpened,
            is AnalyticsEvent.RingtonePreviewed,
            is AnalyticsEvent.RingtoneSet,
            is AnalyticsEvent.RingtoneRestored,
            is AnalyticsEvent.RingtoneShared,
            is AnalyticsEvent.RingtoneDownloaded,
            -> Unit
        }
    }

    override fun identify(userId: String) {
        if (logger == null) return
        val distinctId = userId.trim()
        if (distinctId.isEmpty()) return
        runCatching { AppEventsLogger.setUserID(distinctId) }
    }

    override fun reset() {
        if (logger == null) return
        runCatching { AppEventsLogger.clearUserID() }
    }

    private companion object {
        const val TAG = "MetaProvider"

        /** Meta Standard Event name for successful login. */
        const val META_EVENT_LOGIN = "Login"

        /** Requested property name for content category. */
        const val META_PARAM_CATEGORY = "category"

        const val META_CURRENCY_INR = "INR"

        /**
         * Meta-side checkout value when [AnalyticsEvent.PaymentInitiated] has no amount
         * (matches ₹3 authorization used by Mixpanel payment_success).
         */
        const val DEFAULT_CHECKOUT_VALUE = 3.0

        fun isUsableCredential(value: String): Boolean {
            if (value.isEmpty()) return false
            if (value.startsWith("PLACEHOLDER", ignoreCase = true)) return false
            return true
        }
    }
}
