package com.apnipost.app.features.home.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.apnipost.app.features.editor.presentation.drawCenterCrop
import com.apnipost.app.features.home.data.model.MediaType
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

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
): File {
    val appContext = context.applicationContext
    val workDir = File(appContext.cacheDir, "template_export_${System.currentTimeMillis()}")
    workDir.mkdirs()
    try {
        val overlay = renderPostTemplateOverlayBitmap(
            context = appContext,
            profileImageModel = profileImageModel,
            displayName = displayName,
            geometry = geometry,
            width = PostTemplateExportWidthPx,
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
                    )
                }
            }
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

@OptIn(UnstableApi::class)
private suspend fun exportVideoWithTemplateOverlay(
    appContext: Context,
    mediaUrl: String,
    overlay: Bitmap,
    outputWidth: Int,
    outputHeight: Int,
    workDir: File,
    outputFile: File,
) {
    // Reuse persisted local source when present; download only if missing/corrupt.
    val sourceFile = LocalSourceMediaCache.getOrFetch(
        context = appContext,
        mediaUrl = mediaUrl,
        extension = "mp4",
    )
    LocalSourceMediaCache.pin(mediaUrl)
    try {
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
        val edited = EditedMediaItem.Builder(MediaItem.fromUri(sourceFile.toUri()))
            .setEffects(Effects(/* audioProcessors = */ emptyList(), listOf(presentation, overlayEffect)))
            .build()

        runTransformer(
            appContext = appContext,
            composition = Composition.Builder(
                EditedMediaItemSequence.Builder(edited).build(),
            ).build(),
            outputFile = outputFile,
        )
    } finally {
        LocalSourceMediaCache.unpin(mediaUrl)
    }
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
) {
    val sourceFile = LocalSourceMediaCache.getOrFetch(
        context = appContext,
        mediaUrl = mediaUrl,
        extension = "gif",
    )
    LocalSourceMediaCache.pin(mediaUrl)
    try {
        exportGifFramesWithOverlay(
            appContext = appContext,
            sourceFile = sourceFile,
            overlay = overlay,
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            workDir = workDir,
            outputFile = outputFile,
        )
    } finally {
        LocalSourceMediaCache.unpin(mediaUrl)
    }
}

@OptIn(UnstableApi::class)
private suspend fun exportGifFramesWithOverlay(
    appContext: Context,
    sourceFile: File,
    overlay: Bitmap,
    outputWidth: Int,
    outputHeight: Int,
    workDir: File,
    outputFile: File,
) {
    val movie = FileInputStream(sourceFile).use { input ->
        Movie.decodeStream(input)
    } ?: error("Unable to decode GIF")

    val durationMs = movie.duration().takeIf { it > 0 } ?: 1_000
    val frameIntervalMs = 50 // 20 FPS sampling — closest animated export without a GIF encoder
    val frameDurationUs = frameIntervalMs * 1_000L
    val framesDir = File(workDir, "frames").apply { mkdirs() }
    val frameFiles = ArrayList<File>()

    var timeMs = 0
    var index = 0
    while (timeMs < durationMs) {
        movie.setTime(timeMs)
        val frameW = movie.width().coerceAtLeast(1)
        val frameH = movie.height().coerceAtLeast(1)
        val frameBitmap = Bitmap.createBitmap(frameW, frameH, Bitmap.Config.ARGB_8888)
        val frameCanvas = Canvas(frameBitmap)
        movie.draw(frameCanvas, 0f, 0f)

        val composed = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val composedCanvas = Canvas(composed)
        drawCenterCrop(
            composedCanvas,
            frameBitmap,
            outputWidth.toFloat(),
            outputHeight.toFloat(),
        )
        composedCanvas.drawBitmap(overlay, 0f, 0f, null)
        frameBitmap.recycle()

        val frameFile = File(framesDir, "frame_${index.toString().padStart(4, '0')}.jpg")
        FileOutputStream(frameFile).use { stream ->
            if (!composed.compress(Bitmap.CompressFormat.JPEG, 92, stream)) {
                composed.recycle()
                error("Unable to write GIF export frame")
            }
        }
        composed.recycle()
        frameFiles += frameFile
        index += 1
        timeMs += frameIntervalMs
    }

    if (frameFiles.isEmpty()) {
        error("GIF produced no frames")
    }

    val editedItems = frameFiles.map { file ->
        EditedMediaItem.Builder(MediaItem.fromUri(file.toUri()))
            .setDurationUs(frameDurationUs)
            .setFrameRate(/* frameRate = */ 20)
            .build()
    }

    runTransformer(
        appContext = appContext,
        composition = Composition.Builder(
            EditedMediaItemSequence.Builder(editedItems).build(),
        ).build(),
        outputFile = outputFile,
    )
}

@OptIn(UnstableApi::class)
private suspend fun runTransformer(
    appContext: Context,
    composition: Composition,
    outputFile: File,
) {
    // Media3 requires all Transformer access on its application thread (main Looper).
    withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine<Unit> { cont ->
            val transformer = Transformer.Builder(appContext)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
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

            cont.invokeOnCancellation {
                // cancel() must also run on the Transformer application thread.
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    runCatching { transformer.cancel() }
                } else {
                    Handler(Looper.getMainLooper()).post {
                        runCatching { transformer.cancel() }
                    }
                }
            }
            transformer.start(composition, outputFile.absolutePath)
        }
    }
}
