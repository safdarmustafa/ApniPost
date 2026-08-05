package com.apnipost.app.core.analytics.providers

import android.content.Context
import android.util.Log
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsProvider
import com.apnipost.app.core.constants.AppConfig
import com.mixpanel.android.mpmetrics.MixpanelAPI
import org.json.JSONObject

/**
 * Mixpanel implementation of [AnalyticsProvider].
 *
 * Sole place in the app that may touch the Mixpanel SDK.
 */
class MixpanelProvider : AnalyticsProvider {

    private var mixpanel: MixpanelAPI? = null

    override fun initialize(context: Context) {
        if (mixpanel != null) return

        val token = AppConfig.mixpanelToken.trim()
        if (token.isEmpty()) {
            Log.w(TAG, "MIXPANEL_TOKEN is empty; MixpanelProvider disabled")
            return
        }

        mixpanel = MixpanelAPI.getInstance(context, token, /* optOutTrackingDefault = */ false)
        Log.i(TAG, "Mixpanel initialized")
    }

    override fun track(event: AnalyticsEvent) {
        val api = mixpanel ?: return
        val props = event.properties.toJsonObject()
        if (props.length() == 0) {
            api.track(event.eventName)
        } else {
            api.track(event.eventName, props)
        }
    }

    override fun identify(userId: String) {
        val distinctId = userId.trim()
        if (distinctId.isEmpty()) return
        mixpanel?.identify(distinctId)
    }

    override fun reset() {
        mixpanel?.reset()
    }

    private fun Map<String, Any?>.toJsonObject(): JSONObject {
        val json = JSONObject()
        for ((key, value) in this) {
            if (value == null) continue
            json.put(key, value)
        }
        return json
    }

    private companion object {
        const val TAG = "MixpanelProvider"
    }
}
