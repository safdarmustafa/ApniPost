package com.apnipost.app.features.ringtones.data.local

import android.content.Context
import androidx.core.content.edit
import com.apnipost.app.features.ringtones.data.model.RingtoneTarget

private const val PrefsName = "apnipost_ringtones"
private const val KeyOpened = "opened_ringtones"

/**
 * Small on-device state for ringtones: whether the screen was ever opened
 * (Home's "new" dot) and which ringtone ApniPost last applied per target.
 */
class RingtonePrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)

    val hasOpenedRingtones: Boolean
        get() = prefs.getBoolean(KeyOpened, false)

    fun markRingtonesOpened() {
        prefs.edit { putBoolean(KeyOpened, true) }
    }

    /** Remembers that [ringtoneId] (published as [systemUri]) is now set for [target]. */
    fun saveApplied(target: RingtoneTarget, ringtoneId: String, systemUri: String) {
        prefs.edit {
            putString(idKey(target), ringtoneId)
            putString(uriKey(target), systemUri)
        }
    }

    fun clearApplied(target: RingtoneTarget) {
        prefs.edit {
            remove(idKey(target))
            remove(uriKey(target))
        }
    }

    /** Ringtone id and system Uri last applied for [target], or null. */
    fun applied(target: RingtoneTarget): Pair<String, String>? {
        val id = prefs.getString(idKey(target), null) ?: return null
        val uri = prefs.getString(uriKey(target), null) ?: return null
        return id to uri
    }

    private fun idKey(target: RingtoneTarget) = "applied_id_${target.name}"
    private fun uriKey(target: RingtoneTarget) = "applied_uri_${target.name}"
}
