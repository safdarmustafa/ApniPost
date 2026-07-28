package com.example.apnipost.core.image

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest

/**
 * Builds a Coil model for profile photos.
 * HTTP(S) URLs skip Coil memory/disk cache so overwrites at the same R2 key
 * (e.g. profile/{userId}.jpg) refresh immediately, even with cache-busting query params.
 */
@Composable
fun rememberProfilePhotoModel(model: Any): Any {
    val context = LocalContext.current
    return remember(model) {
        val raw: Any = when (model) {
            is Uri -> model
            is String -> model
            else -> return@remember model
        }
        val asString = when (raw) {
            is Uri -> raw.toString()
            is String -> raw
            else -> return@remember model
        }
        if (!asString.startsWith("http", ignoreCase = true)) {
            return@remember model
        }
        ImageRequest.Builder(context)
            .data(raw)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
}
