package com.apnipost.app.features.ringtones.data.system

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeFileNameTest {

    @Test
    fun removes_characters_not_allowed_in_file_names() {
        assertEquals("Ram Siya Ram 2", safeFileName("Ram Siya Ram / 2"))
        assertEquals("Love Tune", safeFileName("Love: \"Tune\"?"))
    }

    @Test
    fun keeps_hindi_titles() {
        assertEquals("जय माता दी", safeFileName("जय माता दी!"))
    }

    @Test
    fun falls_back_when_nothing_is_left() {
        assertEquals("ApniPost Ringtone", safeFileName("???"))
    }
}
