package com.apnipost.app.core.analytics

import android.content.Context

/**
 * Contract for a pluggable analytics backend (Mixpanel, Meta, Firebase, …).
 *
 * Feature code never depends on this interface directly — only [AnalyticsManager]
 * may call providers.
 */
interface AnalyticsProvider {

    fun initialize(context: Context)

    fun track(event: AnalyticsEvent)

    fun identify(userId: String)

    fun reset()
}
