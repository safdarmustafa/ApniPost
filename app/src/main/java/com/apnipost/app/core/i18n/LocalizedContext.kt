package com.apnipost.app.core.i18n

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Builds a configuration context for [tag].
 *
 * Use only to supply [androidx.compose.ui.platform.LocalConfiguration].
 * Do **not** provide this as [androidx.compose.ui.platform.LocalContext]
 * (breaks [androidx.activity.compose.rememberLauncherForActivityResult]).
 */
fun localizedContextForTag(base: Context, tag: String): Context {
    val locale = Locale.forLanguageTag(normalizeLanguageTag(tag))
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    return base.createConfigurationContext(config)
}
