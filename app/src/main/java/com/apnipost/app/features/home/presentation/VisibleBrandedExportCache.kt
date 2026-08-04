package com.apnipost.app.features.home.presentation

import android.content.Context
import android.net.Uri
import android.util.Log
import com.apnipost.app.features.home.data.model.MediaType
import com.apnipost.app.features.home.data.model.Post
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ExportCacheLogTag = "ApniPostExportCache"
private const val MaxCachedExports = 2

/**
 * Temporary branded-export cache for the currently visible video/GIF (and at most
 * one neighbor). Reuses [exportBrandedMediaMp4]; never persists beyond cacheDir.
 */
internal object VisibleBrandedExportCache {
    private data class Entry(
        val fingerprint: String,
        val file: File,
        val mutex: Mutex = Mutex(),
        @Volatile var ready: Boolean = false,
        @Volatile var job: Job? = null,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    fun fingerprint(
        postId: String,
        mediaUrl: String,
        mediaType: String,
        displayName: String,
        profileKey: String,
        geometry: PostTemplateGeometry,
    ): String {
        return listOf(
            postId,
            mediaUrl,
            mediaType.trim().lowercase(),
            displayName,
            profileKey,
            geometry.heightFactor,
            geometry.photoLeft,
            geometry.photoTop,
            geometry.photoSize,
            geometry.nameCenterX,
            geometry.nameBaselineY,
            geometry.nameFontSize,
            geometry.nameColorArgb,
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
     * Returns cached export if ready, otherwise runs the existing branded export into
     * the cache slot for [post.id].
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
            geometry = geometry,
        )
        getReadyFile(post.id, fp)?.let { return it }

        val entry = obtainEntry(context, post.id, fp)
        return entry.mutex.withLock {
            getReadyFile(post.id, fp)?.let { return@withLock it }
            if (entry.fingerprint != fp) {
                // Slot was retargeted; write into the latest entry for this post.
                val latest = obtainEntry(context, post.id, fp)
                return@withLock exportInto(latest, context, post, mediaType, profileImageModel, displayName, geometry)
            }
            exportInto(entry, context, post, mediaType, profileImageModel, displayName, geometry)
        }
    }

    /**
     * Prefetch branded export for a visible (or imminent) video/GIF post.
     * Keeps at most [MaxCachedExports] files.
     */
    fun prefetch(
        scope: CoroutineScope,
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
            geometry = geometry,
        )
        if (getReadyFile(post.id, fp) != null) {
            trimTo(retainPostIds + post.id)
            return
        }

        val entry = obtainEntry(context, post.id, fp)
        if (entry.job?.isActive == true && entry.fingerprint == fp) {
            trimTo(retainPostIds + post.id)
            return
        }

        entry.job?.cancel()
        entry.job = scope.launch(Dispatchers.IO) {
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
        trimTo(retainPostIds + post.id)
    }

    fun cancel(postId: String) {
        entries[postId]?.job?.cancel()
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

    private fun obtainEntry(context: Context, postId: String, fingerprint: String): Entry {
        val existing = entries[postId]
        if (existing != null && existing.fingerprint == fingerprint) {
            return existing
        }
        existing?.job?.cancel()
        if (existing != null && existing.fingerprint != fingerprint) {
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
        return File(context.cacheDir, "branded_export_cache").also { it.mkdirs() }
    }

    private fun cacheFile(context: Context, postId: String): File {
        val safeId = postId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(cacheDir(context), "$safeId.mp4")
    }

    private fun trimTo(retainPostIds: Set<String>) {
        val keep = retainPostIds.take(MaxCachedExports).toSet()
        val victims = entries.keys.filterNot { it in keep }
        for (id in victims) {
            val removed = entries.remove(id) ?: continue
            removed.job?.cancel()
            runCatching { removed.file.delete() }
        }
        // If still over capacity, drop oldest non-retained insertion order.
        if (entries.size > MaxCachedExports) {
            val overflow = entries.keys.filterNot { it in keep }.take(entries.size - MaxCachedExports)
            for (id in overflow) {
                val removed = entries.remove(id) ?: continue
                removed.job?.cancel()
                runCatching { removed.file.delete() }
            }
        }
    }
}
