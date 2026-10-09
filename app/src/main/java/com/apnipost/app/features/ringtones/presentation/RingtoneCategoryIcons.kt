package com.apnipost.app.features.ringtones.presentation

/**
 * Small emoji before a chip label, matching the Home chips' style. Labels come
 * from `ringtone_categories`; a category not listed here shows no icon.
 */
private val RingtoneCategoryIcons: Map<String, String> = mapOf(
    "Durga" to "🔱",
    "Ganesha" to "🙏",
    "Funny" to "😂",
    "Love" to "❤️",
    "Instrumental" to "🎵",
).mapKeys { (key, _) -> key.trim().lowercase() }

internal fun ringtoneCategoryIcon(name: String): String? =
    RingtoneCategoryIcons[name.trim().lowercase()]
