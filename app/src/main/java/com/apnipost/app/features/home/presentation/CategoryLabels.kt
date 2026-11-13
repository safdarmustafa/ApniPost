package com.apnipost.app.features.home.presentation

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.apnipost.app.R

/**
 * Localized chip labels for Supabase `categories` names (and [AllCategoryName]).
 * Display only: filtering / analytics keep using the English `name`.
 *
 * Keys are matched case-insensitively after trimming. Unmapped names show as-is.
 */
private val CategoryLabelRes: Map<String, Int> = mapOf(
    AllCategoryName to R.string.category_all,
    "Today's Special" to R.string.category_todays_special,
    "Trending" to R.string.category_trending,
    "Tomorrow" to R.string.category_tomorrow,
    "Good Night" to R.string.category_good_night,
    "Motivation" to R.string.category_motivation,
    "Love" to R.string.category_love,
    "New" to R.string.category_new,
    "Sad" to R.string.category_sad,
    "Independence Day" to R.string.category_independence_day,
    "English Quotes" to R.string.category_english_quotes,
    "Jay Bhim" to R.string.category_jay_bhim,
    "Panchayat Chunav" to R.string.category_panchayat_chunav,
    "Dosti" to R.string.category_dosti,
    "Attitude" to R.string.category_attitude,
    "Family" to R.string.category_family,
    "Updesh" to R.string.category_updesh,
    "Bhagwan ji" to R.string.category_bhagwan_ji,
    "Happy Birthday" to R.string.category_happy_birthday,
).mapKeys { (key, _) -> key.trim().lowercase() }

/** Localized label for a category chip, or [name] when unmapped. */
@Composable
internal fun categoryDisplayName(name: String): String {
    val resId = categoryLabelResId(name)
    return if (resId != null) stringResource(resId) else name
}

@StringRes
internal fun categoryLabelResId(name: String): Int? =
    CategoryLabelRes[name.trim().lowercase()]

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
