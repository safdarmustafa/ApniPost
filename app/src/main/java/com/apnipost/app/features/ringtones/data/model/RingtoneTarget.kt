package com.apnipost.app.features.ringtones.data.model

import android.media.RingtoneManager

/** Where a ringtone is applied on the phone. */
enum class RingtoneTarget(val ringtoneManagerType: Int, val analyticsName: String) {
    CALL(RingtoneManager.TYPE_RINGTONE, "call"),
    NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION, "notification"),
    ALARM(RingtoneManager.TYPE_ALARM, "alarm"),
}
