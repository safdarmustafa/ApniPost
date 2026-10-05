package com.apnipost.app.features.home.presentation

/**
 * Devanagari chip labels for the Supabase `categories` names (and the local
 * [AllCategoryName] chip). Display only: filtering, analytics and selection keep
 * using the English `name`, so nothing else depends on this table.
 *
 * Keys are matched case-insensitively after trimming. A category added in the
 * admin panel that is not listed here simply shows its English name until an
 * entry is added.
 */
private val CategoryDevanagariLabels: Map<String, String> = mapOf(
    AllCategoryName to "सभी",
    "Today's Special" to "आज का खास",
    "Trending" to "ट्रेंडिंग",
    "Tomorrow" to "कल",
    "Good Night" to "शुभ रात्रि",
    "Motivation" to "मोटिवेशन",
    "Love" to "प्यार",
    "New" to "नया",
    "Sad" to "उदास",
    "Independence Day" to "स्वतंत्रता दिवस",
    "English Quotes" to "इंग्लिश कोट्स",
    "Jay Bhim" to "जय भीम",
    "Panchayat Chunav" to "पंचायत चुनाव",
    "Dosti" to "दोस्ती",
    "Attitude" to "एटीट्यूड",
    "Family" to "परिवार",
    "Updesh" to "उपदेश",
    "Bhagwan ji" to "भगवान जी",
    "Happy Birthday" to "जन्मदिन मुबारक",
).mapKeys { (key, _) -> key.trim().lowercase() }

/** Devanagari label for a category chip, or [name] itself when unmapped. */
internal fun categoryDisplayName(name: String): String =
    CategoryDevanagariLabels[name.trim().lowercase()] ?: name

/**
 * Small emoji shown before some category labels for a desi, at-a-glance feel.
 * Deliberately only on categories with an obvious symbol; the rest stay text.
 */
private val CategoryIcons: Map<String, String> = mapOf(
    "Today's Special" to "⭐",
    "Trending" to "🔥",
    "Tomorrow" to "📅",
    "Good Night" to "🌙",
    "Love" to "❤️",
    "Independence Day" to "🇮🇳",
    "Panchayat Chunav" to "🗳️",
    "Bhagwan ji" to "🙏",
    "Happy Birthday" to "🎂",
).mapKeys { (key, _) -> key.trim().lowercase() }

/** Emoji for a category chip, or null when the category has none. */
internal fun categoryIcon(name: String): String? = CategoryIcons[name.trim().lowercase()]
