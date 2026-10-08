package com.apnipost.app.features.ringtones.presentation

import com.apnipost.app.features.home.presentation.AllCategoryName

/**
 * Devanagari chip labels for ringtone categories. The `ringtones` table stores
 * English names; a category added in the admin panel that is not listed here
 * shows its English name until an entry is added.
 */
private val RingtoneCategoryLabels: Map<String, String> = mapOf(
    AllCategoryName to "सभी",
    "Durga" to "दुर्गा",
    "Ganesha" to "गणेश",
    "Funny" to "मज़ेदार",
    "Love" to "प्यार",
    "Instrumental" to "धुन",
).mapKeys { (key, _) -> key.trim().lowercase() }

/** Small emoji before a chip label, matching the Home chips' style. */
private val RingtoneCategoryIcons: Map<String, String> = mapOf(
    "Durga" to "🔱",
    "Ganesha" to "🙏",
    "Funny" to "😂",
    "Love" to "❤️",
    "Instrumental" to "🎵",
).mapKeys { (key, _) -> key.trim().lowercase() }

internal fun ringtoneCategoryDisplayName(name: String): String =
    RingtoneCategoryLabels[name.trim().lowercase()] ?: name

internal fun ringtoneCategoryIcon(name: String): String? =
    RingtoneCategoryIcons[name.trim().lowercase()]
