package com.apnipost.app.features.ringtones.data.model

/**
 * Category from the Supabase `ringtone_categories` table, managed in the admin
 * panel. [name] is the English key that `ringtones.category` references;
 * [label] is the chip text (`hindi_name`, or [name] when it has none).
 */
data class RingtoneCategory(
    val name: String,
    val label: String,
)
