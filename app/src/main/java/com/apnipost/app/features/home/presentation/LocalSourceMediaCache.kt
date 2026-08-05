package com.apnipost.app.features.home.presentation

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val LocalSourceLogTag = "ApniPostLocalSource"
private const val MaxCachedSources = 4
private const val CacheDirName = "local_source_media"

/**
 * Lightweight on-disk cache of remote feed media (video/GIF) for branded export.
 * Downloads each URL at most once while valid; playback may also warm the cache.
 */
internal object LocalSourceMediaCache {
    private data class Slot(
        val mutex: Mutex = Mutex(),
        @Volatile var inFlight: CompletableDeferred<File>? = null,
    )

    private val slots = ConcurrentHashMap<String, Slot>()

    /** Refcount of cache keys held by an active export / reader. */
    private val pinnedKeys = ConcurrentHashMap<String, Int>()

    /** Prevents [trim] from deleting a file while Transformer (etc.) is reading it. */
    fun pin(mediaUrl: String) {
        val key = cacheKey(mediaUrl)
        pinnedKeys.merge(key, 1) { a, b -> a + b }
    }

    fun unpin(mediaUrl: String) {
        val key = cacheKey(mediaUrl)
        pinnedKeys.compute(key) { _, count ->
            when {
                count == null || count <= 1 -> null
                else -> count - 1
            }
        }
    }

    /**
     * Returns a local file for [mediaUrl], downloading only when missing/corrupt.
     * [extension] is used for the cached filename (e.g. "mp4", "gif").
     */
    suspend fun getOrFetch(
        context: Context,
        mediaUrl: String,
        extension: String,
    ): File = withContext(Dispatchers.IO) {
        val key = cacheKey(mediaUrl)
        val ext = extension.trim().lowercase().ifBlank { "bin" }
        val target = cacheFile(context, key, ext)

        peekValid(target)?.let {
            touch(it)
            trim(context)
            return@withContext it
        }

        val slot = slots.getOrPut(key) { Slot() }

        var becomeDownloader = false
        lateinit var deferred: CompletableDeferred<File>

        slot.mutex.withLock {
            peekValid(target)?.let {
                touch(it)
                trim(context)
                return@withContext it
            }
            val existing = slot.inFlight
            if (existing != null && !existing.isCancelled) {
                deferred = existing
            } else {
                deferred = CompletableDeferred()
                slot.inFlight = deferred
                becomeDownloader = true
            }
        }

        if (!becomeDownloader) {
            return@withContext deferred.await()
        }

        try {
            val partial = File(target.parentFile, "${target.name}.partial")
            if (partial.exists()) {
                partial.delete()
            }
            downloadUrlToFile(mediaUrl, partial)
            if (!partial.exists() || partial.length() <= 0L) {
                partial.delete()
                error("Local source download empty for $mediaUrl")
            }
            if (target.exists()) {
                target.delete()
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            touch(target)
            trim(context)
            deferred.complete(target)
            target
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            slot.mutex.withLock {
                if (slot.inFlight === deferred) {
                    slot.inFlight = null
                }
            }
            throw t
        } finally {
            slot.mutex.withLock {
                if (slot.inFlight === deferred && deferred.isCompleted) {
                    slot.inFlight = null
                }
            }
        }
    }

    /** Non-suspending peek — null unless a valid cached file already exists. */
    fun peek(
        context: Context,
        mediaUrl: String,
        extension: String,
    ): File? {
        val key = cacheKey(mediaUrl)
        val ext = extension.trim().lowercase().ifBlank { "bin" }
        return peekValid(cacheFile(context, key, ext))?.also { touch(it) }
    }

    private fun peekValid(file: File): File? {
        return if (file.exists() && file.isFile && file.length() > 0L) file else null
    }

    private fun touch(file: File) {
        file.setLastModified(System.currentTimeMillis())
    }

    private fun cacheDir(context: Context): File {
        return File(context.applicationContext.cacheDir, CacheDirName).also { it.mkdirs() }
    }

    private fun cacheFile(context: Context, key: String, extension: String): File {
        return File(cacheDir(context), "$key.$extension")
    }

    private fun cacheKey(mediaUrl: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(mediaUrl.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { b -> "%02x".format(b) }.take(40)
    }

    private fun trim(context: Context) {
        val dir = cacheDir(context)
        val protectedKeys = buildSet {
            slots.forEach { (key, slot) ->
                val inflight = slot.inFlight
                if (inflight != null && !inflight.isCompleted && !inflight.isCancelled) {
                    add(key)
                }
            }
            addAll(pinnedKeys.keys)
        }
        val files = dir.listFiles { f -> f.isFile && !f.name.endsWith(".partial") } ?: return
        if (files.size <= MaxCachedSources) return
        files.sortedByDescending { it.lastModified() }
            .drop(MaxCachedSources)
            .forEach { stale ->
                val key = stale.name.substringBeforeLast('.', missingDelimiterValue = stale.name)
                if (key in protectedKeys) return@forEach
                runCatching { stale.delete() }
                    .onFailure { Log.w(LocalSourceLogTag, "Failed to delete ${stale.name}") }
            }
    }
}

internal fun downloadUrlToFile(mediaUrl: String, destination: File) {
    val connection = (URL(mediaUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 60_000
        instanceFollowRedirects = true
        requestMethod = "GET"
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) {
            error("Media download failed HTTP $code")
        }
        connection.inputStream.use { input ->
            FileOutputStream(destination).use { output ->
                input.copyTo(output)
            }
        }
    } finally {
        connection.disconnect()
    }
}
