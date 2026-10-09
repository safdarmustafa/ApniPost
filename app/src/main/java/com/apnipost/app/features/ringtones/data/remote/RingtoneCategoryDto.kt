package com.apnipost.app.features.ringtones.data.remote

import com.apnipost.app.features.ringtones.data.model.RingtoneCategory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RingtoneCategoryDto(
    val name: String,
    @SerialName("hindi_name")
    val hindiName: String? = null,
    @SerialName("display_order")
    val displayOrder: Int = 0,
)

/** Falls back to [RingtoneCategoryDto.name] when `hindi_name` is null or blank. */
fun RingtoneCategoryDto.toRingtoneCategory(): RingtoneCategory {
    val trimmedName = name.trim()
    return RingtoneCategory(
        name = trimmedName,
        label = hindiName?.trim()?.takeIf { it.isNotEmpty() } ?: trimmedName,
    )
}
