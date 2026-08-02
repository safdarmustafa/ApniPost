package com.apnipost.app.features.subscription.checkout

import android.app.Activity
import com.apnipost.app.BuildConfig
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.CFSubscriptionSession
import com.cashfree.pg.core.api.exception.CFException
import com.cashfree.pg.core.api.subscription.CFSubscriptionPayment
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutTheme

/**
 * Launches Cashfree Subscription Checkout using official SDK APIs only.
 * Does NOT unlock Premium — callers must verify via subscription-status.
 */
object CashfreeSubscriptionCheckout {

    private const val THEME_NAV_COLOR = "#0B1F4D"

    fun launch(
        activity: Activity,
        subscriptionId: String,
        subscriptionSessionId: String,
    ): Result<Unit> {
        return try {
            val session = CFSubscriptionSession.CFSubscriptionSessionBuilder()
                .setEnvironment(resolveEnvironment())
                .setSubscriptionSessionID(subscriptionSessionId)
                .setSubscriptionId(subscriptionId)
                .build()

            val theme = CFWebCheckoutTheme.CFWebCheckoutThemeBuilder()
                .setNavigationBarBackgroundColor(THEME_NAV_COLOR)
                .build()

            val payment = CFSubscriptionPayment.CFSubscriptionCheckoutBuilder()
                .setSubscriptionSession(session)
                .setSubscriptionUITheme(theme)
                .build()

            CFPaymentGatewayService.getInstance()
                .doSubscriptionPayment(activity, payment)

            Result.success(Unit)
        } catch (e: CFException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveEnvironment(): CFSubscriptionSession.Environment {
        return when (BuildConfig.CASHFREE_ENV.trim().uppercase()) {
            "PRODUCTION", "PROD" -> CFSubscriptionSession.Environment.PRODUCTION
            else -> CFSubscriptionSession.Environment.SANDBOX
        }
    }
}
