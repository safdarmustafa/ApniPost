package com.apnipost.app.core.i18n

/** Brief opaque cover while locale swaps — keep short for an instant feel. */
const val LANGUAGE_COVER_HOLD_MS = 32L

/**
 * Fade-out after hold. `0` = snap cover off (no stepped fade / no visible transition).
 */
const val LANGUAGE_COVER_FADE_MS = 0L

/**
 * Whether to show the language switch cover.
 * Never on first composition or when previous tag is unknown/same.
 */
fun shouldShowLanguageSwitchCover(
    isFirstComposition: Boolean,
    previousTag: String?,
    newTag: String,
): Boolean {
    if (isFirstComposition) return false
    if (previousTag == null) return false
    return shouldApplyLanguage(previousTag, newTag)
}

/** Regression guard: Activity must remain [LocalContext] owner for ActivityResult. */
fun mustKeepActivityLocalContext(keepActivityContext: Boolean): Boolean = keepActivityContext
