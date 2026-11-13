package com.apnipost.app.core.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Per-app English / Hindi locale. Survives logout (AppCompat locales, not session).
 *
 * Only [ENGLISH] and [HINDI] are supported; anything else normalizes to English.
 */
object AppLanguage {
    const val ENGLISH = "en"
    const val HINDI = "hi"

    private var tagState by mutableStateOf(readAppliedTag())

    fun apply(tag: String) {
        val locale = normalizeLanguageTag(tag)
        if (!shouldApplyLanguage(tagState, locale)) return
        tagState = locale
        Locale.setDefault(Locale.forLanguageTag(locale))
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(locale))
    }

    fun currentTag(): String = tagState

    private fun readAppliedTag(): String {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        if (!appLocales.isEmpty) {
            return normalizeLanguageTag(appLocales[0]?.toLanguageTag())
        }
        return normalizeLanguageTag(Locale.getDefault().language)
    }
}

/** Exact `hi` → Hindi; everything else (including `hi-IN`) → English. */
internal fun normalizeLanguageTag(tag: String?): String =
    if (tag.equals(AppLanguage.HINDI, ignoreCase = true)) {
        AppLanguage.HINDI
    } else {
        AppLanguage.ENGLISH
    }

internal fun shouldApplyLanguage(current: String, requested: String): Boolean =
    normalizeLanguageTag(current) != normalizeLanguageTag(requested)
