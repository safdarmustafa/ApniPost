package com.apnipost.app.features.ringtones.data.remote

import com.apnipost.app.features.ringtones.data.model.Ringtone
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RingtoneDto(
    val id: String,
    val title: String,
    val category: String,
    @SerialName("audio_url")
    val audioUrl: String,
    @SerialName("duration_sec")
    val durationSec: Int,
    @SerialName("created_at")
    val createdAt: String,
)

/** Trims [RingtoneDto.category] so "Love " and "Love" group as one chip. */
fun RingtoneDto.toRingtone(): Ringtone = Ringtone(
    id = id,
    title = title.trim(),
    category = category.trim(),
    audioUrl = audioUrl.trim(),
    durationSec = durationSec,
    createdAt = createdAt,
)
