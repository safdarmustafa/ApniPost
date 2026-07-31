package com.example.apnipost.core.web

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Opens an HTTPS URL in Chrome Custom Tabs, with a default-browser fallback.
 */
fun openWebsiteUrl(context: Context, url: String) {
    val uri = Uri.parse(url)
    val customTabsPackage = CustomTabsClient.getPackageName(context, null)
    if (customTabsPackage != null) {
        val customTabsIntent = CustomTabsIntent.Builder().build()
        customTabsIntent.intent.setPackage(customTabsPackage)
        customTabsIntent.launchUrl(context, uri)
        return
    }
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            },
        )
    } catch (_: ActivityNotFoundException) {
        // No browser available — nothing else to do.
    }
}
