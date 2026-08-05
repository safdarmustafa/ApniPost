package com.apnipost.app

import android.app.Application
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsManager
import com.apnipost.app.core.analytics.providers.MetaProvider
import com.apnipost.app.core.analytics.providers.MixpanelProvider

/**
 * Process-wide application entry.
 *
 * Initializes analytics once. Feature screens / ViewModels must not initialize
 * analytics providers themselves.
 */
class ApniPostApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        AnalyticsManager.initialize(
            context = this,
            providers = listOf(
                MixpanelProvider(),
                MetaProvider(),
            ),
        )
        AnalyticsManager.track(AnalyticsEvent.AppOpen)
    }
}
