package com.apnipost.app.features.ringtones.presentation

import com.apnipost.app.features.home.presentation.AllCategoryName
import com.apnipost.app.features.ringtones.data.model.Ringtone
import com.apnipost.app.features.ringtones.data.model.RingtoneCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class RingtonesPresentationTest {

    private fun ringtone(id: String, category: String) =
        Ringtone(id = id, title = id, category = category, audioUrl = "", durationSec = 20, createdAt = "")

    @Test
    fun chips_follow_display_order_and_hide_empty_categories() {
        val categories = listOf(
            RingtoneCategory("Durga", "दुर्गा"),
            RingtoneCategory("Diwali", "दिवाली"),
            RingtoneCategory("Love", "Love"),
        )
        val ringtones = listOf(ringtone("1", "Love"), ringtone("2", "Durga"), ringtone("3", "Love"))

        assertEquals(
            listOf(AllRingtoneCategory, categories[0], categories[2]),
            ringtoneChipsOf(categories, ringtones),
        )
    }

    @Test
    fun chips_fall_back_to_ringtone_names_when_table_unavailable() {
        val ringtones = listOf(ringtone("1", "Love"), ringtone("2", "Durga"), ringtone("3", "Love"))

        assertEquals(
            listOf(AllRingtoneCategory, RingtoneCategory("Love", "Love"), RingtoneCategory("Durga", "Durga")),
            ringtoneChipsOf(null, ringtones),
        )
    }

    @Test
    fun selected_category_filters_by_exact_name() {
        val state = RingtonesUiState(
            ringtones = listOf(ringtone("1", "Love"), ringtone("2", "Durga"), ringtone("3", "Love")),
            selectedCategory = "Love",
        )

        assertEquals(listOf("1", "3"), state.visibleRingtones.map { it.id })
    }

    @Test
    fun category_label_uses_chip_label_or_name() {
        val state = RingtonesUiState(
            categories = listOf(AllRingtoneCategory, RingtoneCategory("Durga", "दुर्गा")),
        )

        assertEquals("दुर्गा", state.categoryLabel("Durga"))
        assertEquals("Funny", state.categoryLabel("Funny"))
    }

    @Test
    fun all_shows_every_ringtone() {
        val state = RingtonesUiState(
            ringtones = listOf(ringtone("1", "Love"), ringtone("2", "Durga")),
        )

        assertEquals(2, state.visibleRingtones.size)
    }

    @Test
    fun duration_formats_as_minutes_and_seconds() {
        assertEquals("0:23", formatDuration(23))
        assertEquals("1:05", formatDuration(65))
        assertEquals("0:00", formatDuration(-3))
    }
}
