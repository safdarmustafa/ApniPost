package com.apnipost.app.features.ringtones.presentation

import com.apnipost.app.features.home.presentation.AllCategoryName
import com.apnipost.app.features.ringtones.data.model.Ringtone
import org.junit.Assert.assertEquals
import org.junit.Test

class RingtonesPresentationTest {

    private fun ringtone(id: String, category: String) =
        Ringtone(id = id, title = id, category = category, audioUrl = "", durationSec = 20, createdAt = "")

    @Test
    fun categories_merge_case_and_sort_biggest_first() {
        val ringtones = listOf(
            ringtone("1", "Durga"),
            ringtone("2", "love"),
            ringtone("3", "Love"),
            ringtone("4", "Funny"),
        )

        assertEquals(
            listOf(AllCategoryName, "love", "Durga", "Funny"),
            ringtoneCategoriesOf(ringtones),
        )
    }

    @Test
    fun selected_category_filters_ignoring_case() {
        val state = RingtonesUiState(
            ringtones = listOf(ringtone("1", "love"), ringtone("2", "Love"), ringtone("3", "Durga")),
            selectedCategory = "LOVE",
        )

        assertEquals(listOf("1", "2"), state.visibleRingtones.map { it.id })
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
