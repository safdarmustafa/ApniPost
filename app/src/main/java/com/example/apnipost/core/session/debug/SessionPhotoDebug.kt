package com.example.apnipost.core.session.debug

/**
 * Temporary diagnostics for session profile-photo lifecycle.
 * Classify URI scheme without guessing.
 */
object SessionPhotoDebug {
    private const val TAG = "SessionDebug"

    fun classify(profilePhoto: String?): String {
        if (profilePhoto == null) return "null"
        if (profilePhoto.isEmpty()) return "empty"
        val lower = profilePhoto.lowercase()
        return when {
            lower.startsWith("content://") -> "content_uri"
            lower.startsWith("file://") -> "file_uri"
            lower.startsWith("https://") -> "https_url"
            lower.startsWith("http://") -> "http_url"
            else -> "other"
        }
    }

    fun log(stage: String, profilePhoto: String?, extras: String = "") {
        android.util.Log.d(
            TAG,
            "$stage profilePhoto='$profilePhoto' type=${classify(profilePhoto)}" +
                if (extras.isNotEmpty()) " $extras" else "",
        )
    }
}
