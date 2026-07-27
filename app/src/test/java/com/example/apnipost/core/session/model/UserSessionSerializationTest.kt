package com.example.apnipost.core.session.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit-level round-trip for [UserSession] serialization used by LocalSessionSource.
 */
class UserSessionSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun serialize_and_deserialize_preserves_all_fields() {
        val original = UserSession(
            id = 42L,
            phone = "9876543210",
            name = "Saif",
            profilePhoto = "content://photo/1",
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiry = null,
            lastSyncedAt = 1_700_000_000_000L,
        )

        val encoded = json.encodeToString(UserSession.serializer(), original)
        val decoded = json.decodeFromString(UserSession.serializer(), encoded)

        assertEquals(original, decoded)
        assertNull(decoded.subscriptionExpiry)
        assertEquals(SubscriptionStatus.NONE, decoded.subscriptionStatus)
    }

    @Test
    fun deserialize_accepts_null_optional_fields() {
        val encoded =
            """{"id":1,"phone":"9123456780","name":"A","subscriptionStatus":"TRIAL","lastSyncedAt":99}"""

        val decoded = json.decodeFromString(UserSession.serializer(), encoded)

        assertEquals(1L, decoded.id)
        assertNull(decoded.profilePhoto)
        assertNull(decoded.subscriptionExpiry)
        assertEquals(SubscriptionStatus.TRIAL, decoded.subscriptionStatus)
    }
}
