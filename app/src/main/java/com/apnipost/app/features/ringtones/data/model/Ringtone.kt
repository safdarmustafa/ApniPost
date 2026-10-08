package com.apnipost.app.features.ringtones.data.model

/**
 * Ringtone entity mapped from the Supabase `ringtones` table.
 * [category] is the English name; the UI maps it to a Devanagari label.
 */
data class Ringtone(
    val id: String,
    val title: String,
    val category: String,
    val audioUrl: String,
    val durationSec: Int,
    val createdAt: String,
)
