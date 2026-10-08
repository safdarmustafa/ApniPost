package com.apnipost.app.features.ringtones.data.local

import android.content.Context
import com.apnipost.app.features.ringtones.data.model.Ringtone
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RingtonesCacheDirName = "ringtones"
private const val HttpConnectTimeoutMs = 15_000
private const val HttpReadTimeoutMs = 30_000

/**
 * Local copies of ringtone files under `cacheDir/ringtones/`, used to set,
 * share and save them. Each file is downloaded once and reused; it lives in
 * the cache tree so the existing FileProvider `cache-path` can share it.
 */
class RingtoneFileStore(context: Context) {

    private val dir = File(context.applicationContext.cacheDir, RingtonesCacheDirName)

    suspend fun getOrDownload(ringtone: Ringtone): File = withContext(Dispatchers.IO) {
        val target = File(dir, "${ringtone.id}.mp3")
        if (target.isFile && target.length() > 0) return@withContext target

        dir.mkdirs()
        val temp = File(dir, "${ringtone.id}.part")
        val connection = (URL(ringtone.audioUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = HttpConnectTimeoutMs
            readTimeout = HttpReadTimeoutMs
            instanceFollowRedirects = true
        }
        try {
            check(connection.responseCode in 200..299) {
                "Download failed: HTTP ${connection.responseCode}"
            }
            connection.inputStream.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            check(temp.length() > 0) { "Downloaded file is empty" }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            target
        } catch (t: Throwable) {
            temp.delete()
            throw t
        } finally {
            connection.disconnect()
        }
    }
}
