package com.apnipost.app.features.ringtones.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Decodes a row exactly as Supabase returns it from the `ringtones` table.
 */
class RingtoneDtoTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun decodes_supabase_row_and_maps_to_ringtone() {
        val row = """
            {
              "id": "d7e3d1e3-f0c6-4797-b5c9-da7da8252949",
              "title": "Durga Puja",
              "category": " Durga ",
              "audio_url": "https://media.apnipost.com/ringtones/durga/durga-puja-ringtone-by-lobh-42083.mp3",
              "duration_sec": 24,
              "created_at": "2026-10-08T18:53:23.358411+00:00"
            }
        """.trimIndent()

        val ringtone = json.decodeFromString(RingtoneDto.serializer(), row).toRingtone()

        assertEquals("d7e3d1e3-f0c6-4797-b5c9-da7da8252949", ringtone.id)
        assertEquals("Durga Puja", ringtone.title)
        assertEquals("Durga", ringtone.category)
        assertEquals(
            "https://media.apnipost.com/ringtones/durga/durga-puja-ringtone-by-lobh-42083.mp3",
            ringtone.audioUrl,
        )
        assertEquals(24, ringtone.durationSec)
    }
}
