package com.apnipost.app.core.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {

    @Test
    fun `normalizeLanguageTag maps hi variants only for exact hi`() {
        assertEquals(AppLanguage.HINDI, normalizeLanguageTag("hi"))
        assertEquals(AppLanguage.HINDI, normalizeLanguageTag("HI"))
        assertEquals(AppLanguage.ENGLISH, normalizeLanguageTag("en"))
        assertEquals(AppLanguage.ENGLISH, normalizeLanguageTag("fr"))
        assertEquals(AppLanguage.ENGLISH, normalizeLanguageTag(null))
        assertEquals(AppLanguage.ENGLISH, normalizeLanguageTag("hi-IN"))
    }

    @Test
    fun `shouldApplyLanguage is false for same language`() {
        assertFalse(shouldApplyLanguage("en", "en"))
        assertFalse(shouldApplyLanguage("hi", "HI"))
        assertFalse(shouldApplyLanguage("en", "fr"))
    }

    @Test
    fun `shouldApplyLanguage is true for en hi swap`() {
        assertTrue(shouldApplyLanguage("en", "hi"))
        assertTrue(shouldApplyLanguage("hi", "en"))
    }

    @Test
    fun `shouldShowLanguageSwitchCover skips first composition and null previous`() {
        assertFalse(
            shouldShowLanguageSwitchCover(
                isFirstComposition = true,
                previousTag = null,
                newTag = "hi",
            ),
        )
        assertFalse(
            shouldShowLanguageSwitchCover(
                isFirstComposition = false,
                previousTag = null,
                newTag = "hi",
            ),
        )
        assertFalse(
            shouldShowLanguageSwitchCover(
                isFirstComposition = false,
                previousTag = "en",
                newTag = "en",
            ),
        )
        assertTrue(
            shouldShowLanguageSwitchCover(
                isFirstComposition = false,
                previousTag = "en",
                newTag = "hi",
            ),
        )
    }

    @Test
    fun `cover timings are in production ranges`() {
        // Instant feel: brief hold, snap off (no stepped fade).
        assertTrue(LANGUAGE_COVER_HOLD_MS in 16L..120L)
        assertTrue(LANGUAGE_COVER_FADE_MS == 0L || LANGUAGE_COVER_FADE_MS in 80L..300L)
    }

    @Test
    fun `mustKeepActivityLocalContext regression`() {
        assertTrue(mustKeepActivityLocalContext(true))
        assertFalse(mustKeepActivityLocalContext(false))
    }

    @Test
    fun `localizedLabel prefers hindi when requested and present`() {
        assertEquals(
            "नमस्ते",
            localizedLabel(english = "Hello", hindi = "नमस्ते", language = "hi"),
        )
        assertEquals(
            "Hello",
            localizedLabel(english = "Hello", hindi = "नमस्ते", language = "en"),
        )
        assertEquals(
            "Hello",
            localizedLabel(english = "Hello", hindi = "  ", language = "hi"),
        )
        assertEquals(
            "Hello",
            localizedLabel(english = "Hello", hindi = null, language = "hi"),
        )
    }
}
