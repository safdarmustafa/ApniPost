package com.apnipost.app.features.home.presentation

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import java.io.File

private const val FeedVideoCacheDirName = "feed_video_cache"
private const val FeedVideoCacheMaxBytes = 512L * 1024 * 1024
private const val HttpConnectTimeoutMs = 15_000
private const val HttpReadTimeoutMs = 30_000
private const val LegacyLocalSourceDirName = "local_source_media"

/**
 * One on-disk cache shared by Home feed playback and branded video export.
 *
 * Bytes the player streams are reused by the exporter (and vice versa), so a
 * video is downloaded at most once per device while it stays in the LRU window.
 * [SimpleCache] must be a process-wide singleton per directory.
 */
@OptIn(UnstableApi::class)
internal object FeedMediaCache {
    @Volatile
    private var cache: SimpleCache? = null

    private fun cache(context: Context): SimpleCache {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: run {
                val appContext = context.applicationContext
                deleteLegacyVideoCopies(appContext)
                SimpleCache(
                    File(appContext.cacheDir, FeedVideoCacheDirName),
                    LeastRecentlyUsedCacheEvictor(FeedVideoCacheMaxBytes),
                    StandaloneDatabaseProvider(appContext),
                ).also { cache = it }
            }
        }
    }

    /**
     * Videos used to be duplicated into [LocalSourceMediaCache] for export; that
     * folder now only serves GIF fallbacks, so reclaim the stale MP4 copies.
     */
    private fun deleteLegacyVideoCopies(appContext: Context) {
        Thread {
            File(appContext.cacheDir, LegacyLocalSourceDirName)
                .listFiles { file -> file.isFile && file.name.endsWith(".mp4") }
                ?.forEach { runCatching { it.delete() } }
        }.start()
    }

    fun dataSourceFactory(context: Context): CacheDataSource.Factory {
        val appContext = context.applicationContext
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(HttpConnectTimeoutMs)
            .setReadTimeoutMs(HttpReadTimeoutMs)
        return CacheDataSource.Factory()
            .setCache(cache(appContext))
            .setUpstreamDataSourceFactory(DefaultDataSource.Factory(appContext, http))
            // A cache read/write problem (e.g. OS cleared cacheDir) falls back to network.
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun mediaSourceFactory(context: Context): MediaSource.Factory {
        return DefaultMediaSourceFactory(dataSourceFactory(context))
    }
}
