package com.apnipost.app.features.home.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import coil3.imageLoader
import com.apnipost.app.features.editor.presentation.drawCenterCrop
import com.apnipost.app.features.home.data.model.MediaType
import com.bumptech.glide.gifdecoder.GifDecoder
import com.bumptech.glide.gifdecoder.StandardGifDecoder
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Upper bound on GIF length burned into an export. */
private const val MaxGifExportMs = 15_000L

/** Output frame rate for GIF exports; frame delays are quantized to it. */
private const val GifExportFps = 30L

/** Browsers treat near-zero GIF delays as 100ms; do the same. */
private const val MinGifFrameDelayMs = 20

/** Single-frame (static) GIFs become a short still video, as before. */
private const val StaticGifDurationMs = 1_000

private const val MediaExportLogTag = "ApniPostMediaExport"

/**
 * Video / GIF exports render at 720px wide rather than the 1080px image width:
 * ~2.25x fewer pixels to decode, composite and encode, and WhatsApp compresses
 * shared video to this size or below anyway.
 */
private const val VideoExportWidthPx = 720

/** Explicit target bitrate: smaller files that encode and upload faster. */
private const val VideoExportBitrate = 3_500_000

/** Video exports are capped at this frame rate (sources are often 60fps). */
private const val VideoExportFps = 30f

/** How often encode progress is polled from Transformer. */
private const val ProgressPollMs = 200L

private val TransformerPermit = Semaphore(permits = 1)

/**
 * Transformer's application thread. Not the main thread: Transformer.cancel()
 * blocks until the codecs are released (~100ms on budget devices), which used
 * to freeze the feed whenever a scroll cancelled a background export.
 */
private val TransformerThread: HandlerThread by lazy {
    HandlerThread("ApniPostTransformer").apply { start() }
}
private val TransformerHandler: Handler by lazy { Handler(TransformerThread.looper) }
private val TransformerDispatcher by lazy { TransformerHandler.asCoroutineDispatcher() }

/**
 * Burns the existing [PostTemplateCard] overlay onto video / GIF using the same
 * geometry replay path as image export. Output is always MP4 (GIF re-encode is
 * unsupported; MP4 is the closest animated format already used by the project).
 */
@OptIn(UnstableApi::class)
internal suspend fun exportBrandedMediaMp4(
    context: Context,
    mediaUrl: String,
    mediaType: String,
    profileImageModel: Any,
    displayName: String,
    geometry: PostTemplateGeometry,
    outputFile: File,
    onProgress: (Int) -> Unit = {},
): File {
    val appContext = context.applicationContext
    val workDir = File(appContext.cacheDir, "template_export_${System.nanoTime()}")
    workDir.mkdirs()
    val startedAt = SystemClock.elapsedRealtime()
    try {
        val overlay = evenHeight(
            renderPostTemplateOverlayBitmap(
                context = appContext,
                profileImageModel = profileImageModel,
                displayName = displayName,
                geometry = geometry,
                width = VideoExportWidthPx,
            ),
        )
        try {
            val outputWidth = overlay.width
            val outputHeight = overlay.height
            val normalized = mediaType.trim().lowercase()

            if (outputFile.exists()) {
                outputFile.delete()
            }

            when (normalized) {
                MediaType.GIF -> {
                    exportGifWithTemplateOverlay(
                        appContext = appContext,
                        mediaUrl = mediaUrl,
                        overlay = overlay,
                        outputWidth = outputWidth,
                        outputHeight = outputHeight,
                        workDir = workDir,
                        outputFile = outputFile,
                        onProgress = onProgress,
                    )
                }
                else -> {
                    exportVideoWithTemplateOverlay(
                        appContext = appContext,
                        mediaUrl = mediaUrl,
                        overlay = overlay,
                        outputWidth = outputWidth,
                        outputHeight = outputHeight,
                        workDir = workDir,
                        outputFile = outputFile,
                        onProgress = onProgress,
                    )
                }
            }
            Log.d(
                MediaExportLogTag,
                "Exported $normalized ${outputWidth}x$outputHeight in " +
                    "${SystemClock.elapsedRealtime() - startedAt}ms " +
                    "(${outputFile.length() / 1024}KB)",
            )
            return outputFile
        } finally {
            if (!overlay.isRecycled) {
                overlay.recycle()
            }
        }
    } finally {
        workDir.deleteRecursively()
    }
}

/**
 * H.264 encoders reject (or silently pad) odd dimensions; drop the last row
 * when the template's aspect ratio rounds to an odd height.
 */
private fun evenHeight(overlay: Bitmap): Bitmap {
    if (overlay.height % 2 == 0) return overlay
    val trimmed = Bitmap.createBitmap(overlay, 0, 0, overlay.width, overlay.height - 1)
    if (trimmed !== overlay) overlay.recycle()
    return trimmed
}

@OptIn(UnstableApi::class)
private suspend fun exportVideoWithTemplateOverlay(
    appContext: Context,
    mediaUrl: String,
    overlay: Bitmap,
    outputWidth: Int,
    outputHeight: Int,
    workDir: File,
    outputFile: File,
    onProgress: (Int) -> Unit,
) {
    val bitmapOverlay: TextureOverlay = BitmapOverlay.createStaticBitmapOverlay(
        overlay,
        StaticOverlaySettings.Builder()
            .setScale(/* scaleX = */ 1f, /* scaleY = */ 1f)
            .build(),
    )
    val overlayEffect = OverlayEffect(listOf(bitmapOverlay))
    val presentation = Presentation.createForWidthAndHeight(
        outputWidth,
        outputHeight,
        Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
    )
    // Read the remote URL through the cache the feed player fills: bytes already
    // streamed for playback are reused, only missing ranges hit the network.
    val edited = EditedMediaItem.Builder(MediaItem.fromUri(mediaUrl))
        .setEffects(
            Effects(
                /* audioProcessors = */ emptyList(),
                // Drop to 30fps first: 60fps sources otherwise cost twice the
                // decode-composite-encode work for no visible gain on WhatsApp.
                listOf(
                    FrameDropEffect.createDefaultFrameDropEffect(VideoExportFps),
                    presentation,
                    overlayEffect,
                ),
            ),
        )
        .build()

    runTransformer(
        appContext = appContext,
        composition = Composition.Builder(
            EditedMediaItemSequence.Builder(edited).build(),
        ).build(),
        outputFile = outputFile,
        mediaSourceFactory = FeedMediaCache.mediaSourceFactory(appContext),
        onProgress = onProgress,
    )
}

@OptIn(UnstableApi::class)
private suspend fun exportGifWithTemplateOverlay(
    appContext: Context,
    mediaUrl: String,
    overlay: Bitmap,
    outputWidth: Int,
    outputHeight: Int,
    workDir: File,
    outputFile: File,
    onProgress: (Int) -> Unit,
) {
    val gifBytes = readGifBytes(appContext, mediaUrl)
    exportGifFramesWithOverlay(
        appContext = appContext,
        gifBytes = gifBytes,
        overlay = overlay,
        outputWidth = outputWidth,
        outputHeight = outputHeight,
        workDir = workDir,
        outputFile = outputFile,
        onProgress = onProgress,
    )
}

/**
 * GIF bytes from Coil's shared disk cache (already filled by the feed preview),
 * falling back to a one-off download only when the preview never cached them.
 */
private suspend fun readGifBytes(context: Context, mediaUrl: String): ByteArray =
    withContext(Dispatchers.IO) {
        val diskCache = context.imageLoader.diskCache
        val cached = diskCache?.let { cache ->
            runCatching {
                cache.openSnapshot(mediaUrl)?.use { snapshot ->
                    cache.fileSystem.read(snapshot.data) { readByteArray() }
                }
            }.getOrNull()
        }
        if (cached != null && cached.isNotEmpty()) {
            return@withContext cached
        }
        LocalSourceMediaCache.pin(mediaUrl)
        try {
            LocalSourceMediaCache.getOrFetch(
                context = context,
                mediaUrl = mediaUrl,
                extension = "gif",
            ).readBytes()
        } finally {
            LocalSourceMediaCache.unpin(mediaUrl)
        }
    }

/** Plain allocations; the decoder is short-lived so pooling is unnecessary. */
private object ExportGifBitmapProvider : GifDecoder.BitmapProvider {
    override fun obtain(width: Int, height: Int, config: Bitmap.Config): Bitmap =
        Bitmap.createBitmap(width, height, config)

    override fun release(bitmap: Bitmap) = Unit

    override fun obtainByteArray(size: Int): ByteArray = ByteArray(size)

    override fun release(bytes: ByteArray) = Unit

    override fun obtainIntArray(size: Int): IntArray = IntArray(size)

    override fun release(array: IntArray) = Unit
}

/**
 * Decodes every GIF frame with its real delay (handles disposal / transparency
 * correctly, unlike [android.graphics.Movie]), burns in the overlay, and encodes
 * one image item per distinct frame at [GifExportFps]. Frames shorter than one
 * output frame are folded into the next, so timing stays accurate.
 */
@OptIn(UnstableApi::class)
private suspend fun exportGifFramesWithOverlay(
    appContext: Context,
    gifBytes: ByteArray,
    overlay: Bitmap,
    outputWidth: Int,
    outputHeight: Int,
    workDir: File,
    outputFile: File,
    onProgress: (Int) -> Unit,
) {
    val framesDir = File(workDir, "frames").apply { mkdirs() }
    val frames = ArrayList<Pair<File, Int>>() // file to output-frame count

    withContext(Dispatchers.Default) {
        val decoder = StandardGifDecoder(ExportGifBitmapProvider)
        decoder.setDefaultBitmapConfig(Bitmap.Config.ARGB_8888)
        val status = decoder.read(gifBytes)
        val frameCount = decoder.frameCount
        if (status != GifDecoder.STATUS_OK || frameCount <= 0) {
            decoder.clear()
            error("Unable to decode GIF (status=$status)")
        }

        val composed = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val composedCanvas = Canvas(composed)
        try {
            var elapsedMs = 0L
            var emittedFrames = 0L
            for (index in 0 until frameCount) {
                ensureActive()
                if (elapsedMs >= MaxGifExportMs) break
                decoder.advance()
                val delayMs = if (frameCount == 1) {
                    StaticGifDurationMs
                } else {
                    decoder.nextDelay.coerceAtLeast(MinGifFrameDelayMs)
                }
                // Always decode: later frames are built on top of earlier ones.
                val frame = decoder.nextFrame ?: continue
                elapsedMs += delayMs
                val endFrame = elapsedMs * GifExportFps / 1_000L
                val outputFrames = (endFrame - emittedFrames).toInt()
                if (outputFrames <= 0) {
                    frame.recycle()
                    continue
                }

                composed.eraseColor(Color.BLACK)
                drawCenterCrop(
                    composedCanvas,
                    frame,
                    outputWidth.toFloat(),
                    outputHeight.toFloat(),
                )
                frame.recycle()
                composedCanvas.drawBitmap(overlay, 0f, 0f, null)

                val frameFile = File(framesDir, "frame_${index.toString().padStart(4, '0')}.jpg")
                FileOutputStream(frameFile).use { stream ->
                    if (!composed.compress(Bitmap.CompressFormat.JPEG, 92, stream)) {
                        error("Unable to write GIF export frame")
                    }
                }
                frames += frameFile to outputFrames
                emittedFrames = endFrame
            }
        } finally {
            composed.recycle()
            decoder.clear()
        }
    }

    if (frames.isEmpty()) {
        error("GIF produced no frames")
    }

    val editedItems = frames.map { (file, outputFrames) ->
        EditedMediaItem.Builder(MediaItem.fromUri(file.toUri()))
            .setDurationUs(outputFrames * 1_000_000L / GifExportFps)
            .setFrameRate(/* frameRate = */ GifExportFps.toInt())
            .build()
    }

    runTransformer(
        appContext = appContext,
        composition = Composition.Builder(
            EditedMediaItemSequence.Builder(editedItems).build(),
        ).build(),
        outputFile = outputFile,
        onProgress = onProgress,
    )
}

@OptIn(UnstableApi::class)
private suspend fun runTransformer(
    appContext: Context,
    composition: Composition,
    outputFile: File,
    mediaSourceFactory: MediaSource.Factory? = null,
    onProgress: (Int) -> Unit = {},
) {
    // One encode at a time: devices have few hardware encoders, and parallel
    // sessions fail or slow each other down. Media3 requires all Transformer
    // access on its application thread ([TransformerThread]).
    TransformerPermit.withPermit {
        withContext(TransformerDispatcher) {
            suspendCancellableCoroutine<Unit> { cont ->
                val transformer = Transformer.Builder(appContext)
                    .setLooper(TransformerThread.looper)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setEncoderFactory(
                        DefaultEncoderFactory.Builder(appContext)
                            .setRequestedVideoEncoderSettings(
                                VideoEncoderSettings.Builder()
                                    .setBitrate(VideoExportBitrate)
                                    .build(),
                            )
                            // Devices that cannot honour the request pick the
                            // closest supported configuration instead of failing.
                            .setEnableFallback(true)
                            .build(),
                    )
                    .apply {
                        if (mediaSourceFactory != null) {
                            setAssetLoaderFactory(
                                DefaultAssetLoaderFactory(
                                    appContext,
                                    DefaultDecoderFactory.Builder(appContext).build(),
                                    Clock.DEFAULT,
                                    mediaSourceFactory,
                                    DataSourceBitmapLoader(appContext),
                                ),
                            )
                        }
                    }
                    .addListener(
                        object : Transformer.Listener {
                            override fun onCompleted(
                                composition: Composition,
                                exportResult: ExportResult,
                            ) {
                                if (cont.isActive) cont.resume(Unit)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException,
                            ) {
                                if (cont.isActive) cont.resumeWithException(exportException)
                            }
                        },
                    )
                    .build()

                // Progress must be read on the Transformer application thread.
                val handler = TransformerHandler
                val progressHolder = ProgressHolder()
                var lastProgress = -1
                val pollProgress = object : Runnable {
                    override fun run() {
                        if (!cont.isActive) return
                        val state = runCatching { transformer.getProgress(progressHolder) }
                            .getOrDefault(Transformer.PROGRESS_STATE_UNAVAILABLE)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE &&
                            progressHolder.progress != lastProgress
                        ) {
                            lastProgress = progressHolder.progress
                            onProgress(lastProgress)
                        }
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                            handler.postDelayed(this, ProgressPollMs)
                        }
                    }
                }

                cont.invokeOnCancellation {
                    // cancel() must also run on the Transformer application thread.
                    if (Looper.myLooper() == TransformerThread.looper) {
                        handler.removeCallbacks(pollProgress)
                        runCatching { transformer.cancel() }
                    } else {
                        handler.post {
                            handler.removeCallbacks(pollProgress)
                            runCatching { transformer.cancel() }
                        }
                    }
                }
                transformer.start(composition, outputFile.absolutePath)
                handler.postDelayed(pollProgress, ProgressPollMs)
            }
        }
    }
}
