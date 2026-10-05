package com.apnipost.app.features.home.presentation

import android.content.Context
import android.net.Uri
import android.util.Log
import com.apnipost.app.features.home.data.model.MediaType
import com.apnipost.app.features.home.data.model.Post
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val ExportCacheLogTag = "ApniPostExportCache"

/**
 * Temporary branded-export cache for the currently visible video/GIF and its
 * neighbours. Reuses [exportBrandedMediaMp4]; never persists beyond cacheDir.
 *
 * Each export runs as its own cancellable job in a process-level scope, so
 * scrolling away does not abort it, but superseded / far-away exports are
 * actually stopped (freeing the hardware encoder) instead of running on.
 *
 * Fingerprint uses stable identity fields only (no geometry floats) so layout
 * remeasures do not invalidate or cancel in-flight exports. The cache file name
 * includes the fingerprint, so a superseded export can never write over the
 * file of its replacement.
 */
internal object VisibleBrandedExportCache {
    private class Entry(
        val fingerprint: String,
        val file: File,
    ) {
        @Volatile var ready: Boolean = false
        @Volatile var job: Deferred<File>? = null

        fun readyFile(): File? = file.takeIf { ready && it.exists() && it.length() > 0L }
    }

    private val lock = Any()
    private val entries = HashMap<String, Entry>()

    /** Survives Compose disposal so scroll-away does not abort exports. */
    private val exportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Refcount: download/share readers must not lose their file to [trimTo]. */
    private val pinnedPostIds = ConcurrentHashMap<String, Int>()

    @Volatile private var orphansCleaned = false

    private val _progress = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Encode progress (0-100) of in-flight exports, keyed by post id. */
    val progress: StateFlow<Map<String, Int>> = _progress.asStateFlow()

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

    /**
     * Returns the cached export if ready, otherwise joins or starts the branded
     * export for [post]. A [userInitiated] request (Share / Download tap) first
     * cancels background exports of other posts so it gets the encoder at once.
     */
    suspend fun getOrExport(
        context: Context,
        post: Post,
        profileImageModel: Any,
        displayName: String,
        profileKey: String,
        geometry: PostTemplateGeometry,
        userInitiated: Boolean = false,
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

        // One retry: the job we joined may be cancelled underneath us (e.g. the
        // fingerprint changed). The caller is still waiting, so start afresh.
        var attempt = 0
        while (true) {
            val job = synchronized(lock) {
                val entry = ensureEntryLocked(context, post.id, fp)
                entry.readyFile()?.let { return it }
                if (userInitiated) {
                    cancelOtherExportsLocked(keepPostId = post.id)
                }
                entry.job?.takeIf { it.isActive }
                    ?: startExportLocked(
                        entry = entry,
                        context = context,
                        post = post,
                        mediaType = mediaType,
                        profileImageModel = profileImageModel,
                        displayName = displayName,
                        geometry = geometry,
                    )
            }
            try {
                return job.await()
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                if (attempt++ >= 1) throw e
            }
        }
    }

    /**
     * Starts a background branded export for a visible (or next) video/GIF post.
     * Joins an in-flight export for the same fingerprint; does not restart it.
     * Exports for posts outside [retainPostIds] are cancelled and dropped.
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
        synchronized(lock) {
            val entry = ensureEntryLocked(context, post.id, fp)
            if (entry.readyFile() == null && entry.job?.isActive != true) {
                startExportLocked(
                    entry = entry,
                    context = context,
                    post = post,
                    mediaType = mediaType,
                    profileImageModel = profileImageModel,
                    displayName = displayName,
                    geometry = geometry,
                )
            }
        }
        trimTo(retainPostIds + post.id)
    }

    /** Cancels and drops exports for every post outside [retainPostIds]. */
    fun retainOnly(retainPostIds: Set<String>) {
        trimTo(retainPostIds)
    }

    /** Suspends until the current export job for [postId] (if any) finishes. */
    suspend fun awaitInFlight(postId: String) {
        val job = synchronized(lock) { entries[postId]?.job } ?: return
        job.join()
    }

    private fun startExportLocked(
        entry: Entry,
        context: Context,
        post: Post,
        mediaType: String,
        profileImageModel: Any,
        displayName: String,
        geometry: PostTemplateGeometry,
    ): Deferred<File> {
        val appContext = context.applicationContext
        lateinit var deferred: Deferred<File>
        deferred = exportScope.async(start = CoroutineStart.LAZY) {
            try {
                exportInto(
                    entry = entry,
                    context = appContext,
                    post = post,
                    mediaType = mediaType,
                    profileImageModel = profileImageModel,
                    displayName = displayName,
                    geometry = geometry,
                )
            } catch (t: Throwable) {
                if (t !is CancellationException) {
                    Log.w(ExportCacheLogTag, "Export failed for post=${post.id}", t)
                }
                synchronized(lock) {
                    if (entry.job === deferred) entry.job = null
                }
                throw t
            }
        }
        entry.job = deferred
        deferred.start()
        return deferred
    }

    /**
     * Exports into a temp file and renames on success, so a cancelled or failed
     * export never leaves a truncated file that looks valid.
     */
    private suspend fun exportInto(
        entry: Entry,
        context: Context,
        post: Post,
        mediaType: String,
        profileImageModel: Any,
        displayName: String,
        geometry: PostTemplateGeometry,
    ): File {
        entry.ready = false
        val temp = File(entry.file.parentFile, entry.file.name.removeSuffix(".mp4") + ".tmp.mp4")
        temp.delete()
        entry.file.delete()
        try {
            exportBrandedMediaMp4(
                context = context,
                mediaUrl = post.mediaUrl,
                mediaType = mediaType,
                profileImageModel = profileImageModel,
                displayName = displayName,
                geometry = geometry,
                outputFile = temp,
                onProgress = { percent ->
                    _progress.update { it + (post.id to percent) }
                },
            )
            if (!temp.exists() || temp.length() <= 0L) {
                error("Branded export produced empty file for post=${post.id}")
            }
            if (!temp.renameTo(entry.file)) {
                temp.copyTo(entry.file, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        } finally {
            _progress.update { it - post.id }
        }
        entry.ready = true
        return entry.file
    }

    /**
     * Returns the entry for [fingerprint]. Cancels the previous export only when
     * the identity fingerprint genuinely changes (e.g. profile/name/media).
     */
    private fun ensureEntryLocked(context: Context, postId: String, fingerprint: String): Entry {
        cleanOrphansOnceLocked(context)
        val existing = entries[postId]
        if (existing != null && existing.fingerprint == fingerprint) {
            return existing
        }
        if (existing != null) {
            discardLocked(postId, existing)
        }
        val file = cacheFile(context, postId, fingerprint)
        file.parentFile?.mkdirs()
        val created = Entry(fingerprint = fingerprint, file = file)
        entries[postId] = created
        return created
    }

    private fun cancelOtherExportsLocked(keepPostId: String) {
        entries.forEach { (id, entry) ->
            if (id == keepPostId || pinnedPostIds.containsKey(id)) return@forEach
            val job = entry.job ?: return@forEach
            if (job.isActive) {
                job.cancel()
                entry.job = null
            }
        }
    }

    /** Cancels any running export and deletes the file unless a reader holds it. */
    private fun discardLocked(postId: String, entry: Entry) {
        entry.job?.cancel()
        entry.job = null
        entry.ready = false
        if (!pinnedPostIds.containsKey(postId)) {
            runCatching { entry.file.delete() }
        }
    }

    /**
     * Drops entries outside [retainPostIds], cancelling their exports so the
     * encoder is free for the post the user is actually looking at.
     */
    private fun trimTo(retainPostIds: Set<String>) {
        synchronized(lock) {
            val victims = entries.keys.filter {
                it !in retainPostIds && !pinnedPostIds.containsKey(it)
            }
            for (id in victims) {
                val removed = entries.remove(id) ?: continue
                discardLocked(id, removed)
            }
        }
    }

    /** Reclaims files left by a previous process, before this one writes any. */
    private fun cleanOrphansOnceLocked(context: Context) {
        if (orphansCleaned) return
        orphansCleaned = true
        cacheDir(context).listFiles()?.forEach { file ->
            if (file.isFile) runCatching { file.delete() }
        }
    }

    private fun cacheDir(context: Context): File {
        return File(context.applicationContext.cacheDir, "branded_export_cache").also { it.mkdirs() }
    }

    private fun cacheFile(context: Context, postId: String, fingerprint: String): File {
        val safeId = postId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val fpHash = MessageDigest.getInstance("SHA-256")
            .digest(fingerprint.toByteArray(Charsets.UTF_8))
            .joinToString("") { b -> "%02x".format(b) }
            .take(12)
        return File(cacheDir(context), "${safeId}_$fpHash.mp4")
    }
}
