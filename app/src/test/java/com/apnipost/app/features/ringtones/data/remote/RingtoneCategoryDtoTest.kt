package com.apnipost.app.features.ringtones.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Decodes rows exactly as Supabase returns them from `ringtone_categories`.
 */
class RingtoneCategoryDtoTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun uses_hindi_name_as_label() {
        val row = """{ "name": "Durga", "hindi_name": "दुर्गा", "display_order": 1 }"""

        val category = json.decodeFromString(RingtoneCategoryDto.serializer(), row).toRingtoneCategory()

        assertEquals("Durga", category.name)
        assertEquals("दुर्गा", category.label)
    }

    @Test
    fun falls_back_to_name_when_hindi_name_null_or_blank() {
        val nullRow = """{ "name": "Funny", "hindi_name": null, "display_order": 2 }"""
        val blankRow = """{ "name": "Love", "hindi_name": "  ", "display_order": 3 }"""

        assertEquals("Funny", json.decodeFromString(RingtoneCategoryDto.serializer(), nullRow).toRingtoneCategory().label)
        assertEquals("Love", json.decodeFromString(RingtoneCategoryDto.serializer(), blankRow).toRingtoneCategory().label)
    }
}
