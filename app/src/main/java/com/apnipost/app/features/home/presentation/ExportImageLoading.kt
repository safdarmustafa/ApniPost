package com.apnipost.app.features.home.presentation

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import com.apnipost.app.features.editor.presentation.decodeProfile

/** Profile photo is drawn at ~10% of the 1080px export; 512px is plenty. */
private const val ExportProfileMaxPx = 512

/**
 * Loads the feed image for export through the app's Coil singleton, so the copy
 * already on disk from the Home preview is reused (no re-download) and the
 * decode is downsampled to cover [width] x [height] instead of full resolution.
 *
 * Memory cache is bypassed so the returned bitmap is owned by the caller and
 * safe to recycle. Returns null when the image cannot be loaded.
 */
internal suspend fun loadExportTemplateBitmap(
    context: Context,
    url: String,
    width: Int,
    height: Int,
): Bitmap? {
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(width, height)
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .allowHardware(false)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .build()
    return executeForBitmap(context, request)
}

/**
 * Loads the profile photo for export, downsampled to [ExportProfileMaxPx].
 * Remote URLs keep caching disabled, matching [rememberProfilePhotoModel], so a
 * re-uploaded photo at the same URL is never served stale.
 */
internal suspend fun loadExportProfileBitmap(
    context: Context,
    model: Any,
): Bitmap? {
    val data: Any = when (model) {
        is Uri -> model
        is String -> model
        // Bundled drawable (profile_dummy) is small; keep the existing decode.
        else -> return decodeProfile(context, model)
    }
    val isRemote = data.toString().startsWith("http", ignoreCase = true)
    val request = ImageRequest.Builder(context)
        .data(data)
        .size(ExportProfileMaxPx, ExportProfileMaxPx)
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .allowHardware(false)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .apply {
            if (isRemote) diskCachePolicy(CachePolicy.DISABLED)
        }
        .build()
    return executeForBitmap(context, request)
}

private suspend fun executeForBitmap(context: Context, request: ImageRequest): Bitmap? {
    val result = context.imageLoader.execute(request)
    return (result as? SuccessResult)?.image?.toBitmap()
}
