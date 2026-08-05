package com.apnipost.app.features.home.presentation

import android.content.Context
import android.net.Uri
import android.util.Log
import com.apnipost.app.features.home.data.model.MediaType
import com.apnipost.app.features.home.data.model.Post
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ExportCacheLogTag = "ApniPostExportCache"
private const val MaxCachedExports = 2

/**
 * Temporary branded-export cache for the currently visible video/GIF (and at most
 * one neighbor). Reuses [exportBrandedMediaMp4]; never persists beyond cacheDir.
 *
 * Fingerprint uses stable identity fields only (no geometry floats) so layout
 * remasures do not invalidate or cancel in-flight exports.
 */
internal object VisibleBrandedExportCache {
    private data class Entry(
        val fingerprint: String,
        val file: File,
        val mutex: Mutex = Mutex(),
        @Volatile var ready: Boolean = false,
        @Volatile var inFlight: CompletableDeferred<File>? = null,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    /** Survives Compose disposal so scroll-away does not abort exports. */
    private val exportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Refcount: download/share readers must not lose their file to [trimTo]. */
    private val pinnedPostIds = ConcurrentHashMap<String, Int>()

    fun pin(postId: String) {
        pinnedPostIds.merge(postId, 1) { a, b -> a + b }
    }

    fun unpin(postId: String) {
        pinnedPostIds.compute(postId) { _, count ->
            when {
                count == null || count <= 1 -> null
                else -> count - 1
            }
        }
    }

    /** Release a share pin after WhatsApp has had time to open the FileProvider URI. */
    fun unpinLater(postId: String, delayMs: Long = 120_000L) {
        exportScope.launch {
            delay(delayMs)
            unpin(postId)
        }
    }

    fun fingerprint(
        postId: String,
        mediaUrl: String,
        mediaType: String,
        displayName: String,
        profileKey: String,
    ): String {
        return listOf(
            postId,
            mediaUrl,
            mediaType.trim().lowercase(),
            displayName,
            profileKey,
        ).joinToString("|")
    }

    fun profileKey(localPhotoUri: Uri?, sessionProfilePhotoUri: Uri?): String {
        return localPhotoUri?.toString()
            ?: sessionProfilePhotoUri?.toString()
            ?: "profile_dummy"
    }

    /** Returns a ready cache file when fingerprint matches; otherwise null. */
    fun getReadyFile(postId: String, fingerprint: String): File? {
        val entry = entries[postId] ?: return null
        val file = entry.file
        return if (entry.ready &&
            entry.fingerprint == fingerprint &&
            file.exists() &&
            file.length() > 0L
        ) {
            file
        } else {
            null
        }
    }

    /**
     * Returns cached export if ready, otherwise runs / joins the existing branded
     * export for [post.id]. Geometry is used only for rendering, not identity.
     */
    suspend fun getOrExport(
        context: Context,
        post: Post,
        profileImageModel: Any,
        displayName: String,
        profileKey: String,
        geometry: PostTemplateGeometry,
    ): File {
        val mediaType = post.mediaType.trim().lowercase()
        require(mediaType == MediaType.VIDEO || mediaType == MediaType.GIF) {
            "Export cache is only for video/gif"
        }
        val fp = fingerprint(
            postId = post.id,
            mediaUrl = post.mediaUrl,
            mediaType = mediaType,
            displayName = displayName,
            profileKey = profileKey,
        )
        getReadyFile(post.id, fp)?.let { return it }

        val entry = ensureEntry(context, post.id, fp)

        var becomeExporter = false
        lateinit var deferred: CompletableDeferred<File>

        entry.mutex.withLock {
            getReadyFile(post.id, fp)?.let { return it }

            val existing = entry.inFlight
            if (existing != null && !existing.isCancelled) {
                deferred = existing
            } else {
                deferred = CompletableDeferred()
                entry.inFlight = deferred
                becomeExporter = true
            }
        }

        if (!becomeExporter) {
            return deferred.await()
        }

        try {
            val file = exportInto(
                entry = entry,
                context = context,
                post = post,
                mediaType = mediaType,
                profileImageModel = profileImageModel,
                displayName = displayName,
                geometry = geometry,
            )
            deferred.complete(file)
            return file
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            entry.mutex.withLock {
                if (entry.inFlight === deferred) {
                    entry.inFlight = null
                }
            }
            throw t
        } finally {
            entry.mutex.withLock {
                if (entry.inFlight === deferred && deferred.isCompleted) {
                    entry.inFlight = null
                }
            }
        }
    }

    /**
     * Prefetch branded export for a visible (or Imminent) video/GIF post.
     * Joins an in-flight export for the same fingerprint; does not cancel it.
     * Uses a process-level scope so leaving composition does not abort work.
     */
    fun prefetch(
        context: Context,
        post: Post,
        profileImageModel: Any,
        displayName: String,
        profileKey: String,
        geometry: PostTemplateGeometry,
        retainPostIds: Set<String>,
    ) {
        val mediaType = post.mediaType.trim().lowercase()
        if (mediaType != MediaType.VIDEO && mediaType != MediaType.GIF) return

        val fp = fingerprint(
            postId = post.id,
            mediaUrl = post.mediaUrl,
            mediaType = mediaType,
            displayName = displayName,
            profileKey = profileKey,
        )
        if (getReadyFile(post.id, fp) != null) {
            trimTo(context, retainPostIds + post.id)
            return
        }

        val entry = ensureEntry(context, post.id, fp)
        if (entry.inFlight != null && !entry.inFlight!!.isCancelled) {
            trimTo(context, retainPostIds + post.id)
            return
        }

        exportScope.launch {
            runCatching {
                getOrExport(
                    context = context,
                    post = post,
                    profileImageModel = profileImageModel,
                    displayName = displayName,
                    profileKey = profileKey,
                    geometry = geometry,
                )
            }.onFailure { error ->
                Log.w(ExportCacheLogTag, "Prefetch failed for post=${post.id}", error)
            }
        }
        trimTo(context, retainPostIds + post.id)
    }

    private suspend fun exportInto(
        entry: Entry,
        context: Context,
        post: Post,
        mediaType: String,
        profileImageModel: Any,
        displayName: String,
        geometry: PostTemplateGeometry,
    ): File = withContext(Dispatchers.IO) {
        entry.ready = false
        if (entry.file.exists()) {
            entry.file.delete()
        }
        exportBrandedMediaMp4(
            context = context,
            mediaUrl = post.mediaUrl,
            mediaType = mediaType,
            profileImageModel = profileImageModel,
            displayName = displayName,
            geometry = geometry,
            outputFile = entry.file,
        )
        entry.ready = entry.file.exists() && entry.file.length() > 0L
        if (!entry.ready) {
            error("Branded export produced empty file for post=${post.id}")
        }
        entry.file
    }

    /**
     * Returns the entry for [fingerprint]. Cancels an in-flight export only when
     * the identity fingerprint genuinely changes (e.g. profile/name/media).
     */
    private fun ensureEntry(context: Context, postId: String, fingerprint: String): Entry {
        val existing = entries[postId]
        if (existing != null && existing.fingerprint == fingerprint) {
            return existing
        }
        if (existing != null) {
            existing.inFlight?.cancel()
            existing.inFlight = null
            existing.ready = false
            runCatching { existing.file.delete() }
        }
        val file = cacheFile(context, postId)
        file.parentFile?.mkdirs()
        val created = Entry(fingerprint = fingerprint, file = file)
        entries[postId] = created
        return created
    }

    private fun cacheDir(context: Context): File {
        return File(context.applicationContext.cacheDir, "branded_export_cache").also { it.mkdirs() }
    }

    private fun cacheFile(context: Context, postId: String): File {
        val safeId = postId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(cacheDir(context), "$safeId.mp4")
    }

    /**
     * Drops idle entries outside [retainPostIds]. Never cancels or deletes an
     * export that is still in flight.
     */
    private fun trimTo(context: Context, retainPostIds: Set<String>) {
        val keep = retainPostIds.take(MaxCachedExports).toSet()
        val victims = entries.keys.filterNot { it in keep }
        for (id in victims) {
            if (pinnedPostIds.containsKey(id)) continue
            val removed = entries[id] ?: continue
            val active = removed.inFlight?.takeIf { !it.isCompleted && !it.isCancelled }
            if (active != null) continue
            entries.remove(id, removed)
            removed.inFlight = null
            runCatching { removed.file.delete() }
        }
        // Reclaim orphan files from previous process sessions.
        val knownNames = entries.values.map { it.file.name }.toSet()
        cacheDir(context).listFiles()?.forEach { file ->
            if (file.isFile && file.name !in knownNames) {
                runCatching { file.delete() }
            }
        }
    }
}
