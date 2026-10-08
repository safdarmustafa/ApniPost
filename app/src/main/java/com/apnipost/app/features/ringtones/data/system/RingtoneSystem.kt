package com.apnipost.app.features.ringtones.data.system

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.apnipost.app.features.ringtones.data.model.Ringtone
import com.apnipost.app.features.ringtones.data.model.RingtoneTarget
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val AppFolderName = "ApniPost"
private const val AudioMimeType = "audio/mpeg"

/**
 * Talks to Android for ringtones: publishes the file into MediaStore so the
 * system can play it, then sets it as the default call / notification / alarm
 * sound. Setting a default needs the special WRITE_SETTINGS permission
 * ([canWriteSettings]); on Android 9 and below, writing to shared storage also
 * needs WRITE_EXTERNAL_STORAGE ([needsLegacyStoragePermission]).
 */
class RingtoneSystem(context: Context) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    fun canWriteSettings(): Boolean = Settings.System.canWrite(appContext)

    fun needsLegacyStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED

    /** Current default sound for [target]; null means "None" (silent). */
    fun currentDefault(target: RingtoneTarget): Uri? =
        runCatching {
            RingtoneManager.getActualDefaultRingtoneUri(appContext, target.ringtoneManagerType)
        }.getOrNull()

    /**
     * Sets [file] as the default sound for [target].
     * @return the MediaStore Uri now set, and the Uri that was set before (for undo).
     */
    suspend fun apply(
        ringtone: Ringtone,
        file: File,
        target: RingtoneTarget,
    ): AppliedRingtone = withContext(Dispatchers.IO) {
        val previous = currentDefault(target)
        val uri = publishRingtone(ringtone, file, target)
        RingtoneManager.setActualDefaultRingtoneUri(appContext, target.ringtoneManagerType, uri)
        AppliedRingtone(uri = uri, previousUri = previous)
    }

    /** Puts back the sound that was set before [apply] (null restores "None"). */
    suspend fun restore(target: RingtoneTarget, previousUri: Uri?) = withContext(Dispatchers.IO) {
        RingtoneManager.setActualDefaultRingtoneUri(
            appContext,
            target.ringtoneManagerType,
            previousUri,
        )
    }

    /** Saves a copy into Music/ApniPost so it shows in the phone's music and file apps. */
    suspend fun saveToMusic(ringtone: Ringtone, file: File): Uri = withContext(Dispatchers.IO) {
        val fileName = "${safeFileName(ringtone.title)}.mp3"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, ringtone.title)
                put(MediaStore.Audio.Media.MIME_TYPE, AudioMimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$AppFolderName")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
            }
            insertWithBytes(audioCollection(), values, file)
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), AppFolderName)
            val outFile = uniqueFile(dir, fileName)
            file.copyTo(outFile, overwrite = false)
            scanLegacyFile(outFile)
        }
    }

    /**
     * Finds this ringtone's earlier MediaStore entry (so repeated sets do not
     * create duplicates) or creates one, and marks it for [target] so it also
     * appears in the system sound pickers.
     */
    private fun publishRingtone(ringtone: Ringtone, file: File, target: RingtoneTarget): Uri {
        val fileName = "apnipost_${ringtone.id}.mp3"
        val existing = findPublished(fileName)
        if (existing != null) {
            resolver.update(existing, ContentValues().apply { put(flagColumn(target), 1) }, null, null)
            return existing
        }

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.TITLE, ringtone.title)
            put(MediaStore.Audio.Media.ARTIST, AppFolderName)
            put(MediaStore.Audio.Media.MIME_TYPE, AudioMimeType)
            put(flagColumn(target), 1)
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Audio.Media.RELATIVE_PATH, ringtonesRelativePath())
            insertWithBytes(audioCollection(), values, file)
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES), AppFolderName)
            dir.mkdirs()
            val outFile = File(dir, fileName)
            file.copyTo(outFile, overwrite = true)
            @Suppress("DEPRECATION")
            values.put(MediaStore.Audio.Media.DATA, outFile.absolutePath)
            resolver.insert(audioCollection(), values) ?: error("Unable to create MediaStore entry")
        }
    }

    private fun findPublished(fileName: String): Uri? {
        val (selection, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?" to
                arrayOf(fileName, "${ringtonesRelativePath()}/")
        } else {
            val path = File(
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES), AppFolderName),
                fileName,
            ).absolutePath
            @Suppress("DEPRECATION")
            "${MediaStore.Audio.Media.DATA} = ?" to arrayOf(path)
        }
        return runCatching {
            resolver.query(
                audioCollection(),
                arrayOf(MediaStore.Audio.Media._ID),
                selection,
                args,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    ContentUris.withAppendedId(audioCollection(), cursor.getLong(0))
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun insertWithBytes(collection: Uri, values: ContentValues, file: File): Uri {
        values.put(MediaStore.Audio.Media.IS_PENDING, 1)
        val uri = resolver.insert(collection, values) ?: error("Unable to create MediaStore entry")
        try {
            resolver.openOutputStream(uri)?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            } ?: error("Unable to open MediaStore output stream")
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                null,
                null,
            )
            return uri
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    private suspend fun scanLegacyFile(file: File): Uri =
        suspendCancellableCoroutine { continuation ->
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(file.absolutePath),
                arrayOf(AudioMimeType),
            ) { _, uri ->
                continuation.resumeWith(Result.success(uri ?: Uri.fromFile(file)))
            }
        }

    private fun audioCollection(): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

    private fun ringtonesRelativePath() = "${Environment.DIRECTORY_RINGTONES}/$AppFolderName"

    private fun flagColumn(target: RingtoneTarget): String = when (target) {
        RingtoneTarget.CALL -> MediaStore.Audio.Media.IS_RINGTONE
        RingtoneTarget.NOTIFICATION -> MediaStore.Audio.Media.IS_NOTIFICATION
        RingtoneTarget.ALARM -> MediaStore.Audio.Media.IS_ALARM
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        dir.mkdirs()
        val base = fileName.substringBeforeLast('.')
        var candidate = File(dir, fileName)
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index).mp3")
            index++
        }
        return candidate
    }
}

data class AppliedRingtone(val uri: Uri, val previousUri: Uri?)

/** "Ram Siya Ram / 2" → "Ram Siya Ram 2": keeps letters (any script), digits, spaces, - and _. */
internal fun safeFileName(title: String): String =
    title.replace(Regex("[^\\p{L}\\p{M}\\p{N} _-]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { "ApniPost Ringtone" }
        .take(60)
