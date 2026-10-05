package com.apnipost.app.features.home.presentation

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.system.Os
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream

/**
 * Saves a locally-exported branded media file (MP4) into the device gallery.
 */
internal fun saveExportedMp4ToGallery(
    context: Context,
    sourceFile: File,
    displayName: String,
): Uri {
    val resolver = context.contentResolver
    val fileName = "$displayName.mp4"
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MOVIES + "/ApniPost",
            )
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
    }

    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }

    val uri = resolver.insert(collection, values)
        ?: error("Unable to create MediaStore entry")

    try {
        resolver.openOutputStream(uri)?.use { output ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(output)
            }
        } ?: error("Unable to open MediaStore output stream")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    } catch (t: Throwable) {
        resolver.delete(uri, null, null)
        throw t
    }
}

/**
 * Shares an already-exported branded MP4 via FileProvider without copying.
 * [sourceFile] must live under the app cache tree (see [file_paths]).
 */
internal fun fileProviderUriForMp4(
    context: Context,
    sourceFile: File,
): Pair<Uri, String> {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        sourceFile,
    )
    return uri to "video/mp4"
}

/**
 * Gives a branded export a stable share path in cache and returns a shareable
 * FileProvider Uri. Uses a hard link (instant, no extra disk) so cache trims of
 * [sourceFile] cannot pull the bytes away; falls back to a copy if linking fails.
 */
internal fun cacheExportedMp4ForShare(
    context: Context,
    sourceFile: File,
    fileBaseName: String,
): Pair<Uri, String> {
    val file = File(context.cacheDir, "$fileBaseName.mp4")
    file.delete()
    val linked = runCatching { Os.link(sourceFile.absolutePath, file.absolutePath) }.isSuccess
    if (!linked) {
        sourceFile.copyTo(file, overwrite = true)
    }
    return fileProviderUriForMp4(context, file)
}
