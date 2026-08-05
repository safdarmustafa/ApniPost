package com.apnipost.app.core.analytics

import android.content.Context
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single application entry point for analytics.
 *
 * Features call this object only. Provider SDKs (Mixpanel, Meta, …) stay behind
 * [AnalyticsProvider] implementations registered at app start.
 */
object AnalyticsManager {

    private const val TAG = "AnalyticsManager"

    private val initialized = AtomicBoolean(false)
    private val providers = CopyOnWriteArrayList<AnalyticsProvider>()

    /**
     * Initializes and registers [providers] once per process.
     * Safe to call again — subsequent calls are no-ops.
     */
    fun initialize(context: Context, providers: List<AnalyticsProvider>) {
        if (!initialized.compareAndSet(false, true)) {
            Log.d(TAG, "Already initialized; ignoring duplicate initialize()")
            return
        }

        val appContext = context.applicationContext
        providers.forEach { provider ->
            runCatching {
                provider.initialize(appContext)
                this.providers += provider
            }.onFailure { error ->
                Log.e(TAG, "Failed to initialize ${provider.javaClass.simpleName}", error)
            }
        }
    }

    fun track(event: AnalyticsEvent) {
        if (!initialized.get()) {
            Log.w(TAG, "track() before initialize(); dropping ${event.eventName}")
            return
        }
        providers.forEach { provider ->
            runCatching { provider.track(event) }
                .onFailure { error ->
                    Log.e(TAG, "track failed on ${provider.javaClass.simpleName}", error)
                }
        }
    }

    fun identify(userId: String) {
        if (!initialized.get()) {
            Log.w(TAG, "identify() before initialize()")
            return
        }
        providers.forEach { provider ->
            runCatching { provider.identify(userId) }
                .onFailure { error ->
                    Log.e(TAG, "identify failed on ${provider.javaClass.simpleName}", error)
                }
        }
    }

    fun reset() {
        if (!initialized.get()) {
            Log.w(TAG, "reset() before initialize()")
            return
        }
        providers.forEach { provider ->
            runCatching { provider.reset() }
                .onFailure { error ->
                    Log.e(TAG, "reset failed on ${provider.javaClass.simpleName}", error)
                }
        }
    }
}
