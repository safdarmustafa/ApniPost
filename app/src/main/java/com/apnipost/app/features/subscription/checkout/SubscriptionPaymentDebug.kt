package com.apnipost.app.features.subscription.checkout

import android.util.Log
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * TEMPORARY debug timeline logger for Cashfree Failure/Verify spinner investigation.
 * Filter Logcat: tag SubPayDebug
 */
object SubscriptionPaymentDebug {

    const val TAG = "SubPayDebug"

    private val epochMs = AtomicLong(0L)

    /** Start a fresh relative clock (e.g. when Cashfree checkout opens). */
    fun startTimeline(reason: String) {
        epochMs.set(System.currentTimeMillis())
        log("EPOCH RESET ($reason)")
    }

    /** Clear epoch so the next VERIFY/FAILURE callback anchors at 00:00. */
    fun armForNextCallback(reason: String) {
        epochMs.set(0L)
        Log.d(TAG, "armed for next callback ($reason) — clock starts on VERIFY/FAILURE")
    }

    /**
     * If no epoch yet (callback before startTimeline), anchor clock on first event
     * without resetting a timeline that already includes an earlier callback.
     */
    fun ensureTimeline(reason: String) {
        val now = System.currentTimeMillis()
        if (epochMs.compareAndSet(0L, now)) {
            Log.d(TAG, String.format(Locale.US, "%02d:%02d.%03d | %s", 0, 0, 0, "EPOCH RESET ($reason)"))
        }
    }

    fun log(message: String) {
        val now = System.currentTimeMillis()
        var start = epochMs.get()
        if (start == 0L) {
            epochMs.compareAndSet(0L, now)
            start = epochMs.get()
        }
        val elapsed = now - start
        val totalSec = elapsed / 1000L
        val mm = totalSec / 60L
        val ss = totalSec % 60L
        val ms = (elapsed % 1000L).toInt()
        Log.d(
            TAG,
            String.format(Locale.US, "%02d:%02d.%03d | %s", mm, ss, ms, message),
        )
    }
}
