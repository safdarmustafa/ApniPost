package com.apnipost.app.core.i18n

/**
 * Picks Hindi label when language is Hindi and [hindi] is non-blank; else [english].
 */
fun localizedLabel(english: String, hindi: String?, language: String?): String {
    return if (normalizeLanguageTag(language) == AppLanguage.HINDI) {
        hindi?.trim()?.takeIf { it.isNotEmpty() } ?: english
    } else {
        english
    }
}
