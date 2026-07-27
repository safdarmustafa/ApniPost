package com.example.apnipost.core.image.optimizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Production-grade local image optimizer.
 *
 * Input: cropped image [Uri]
 * Output: a new optimized image [Uri] suitable for later upload
 *
 * Never uploads, never calls APIs, never touches session or backend.
 * Quality is the priority — resize only when needed, high JPEG quality,
 * and skip recompression when the source is already upload-ready.
 */
class ImageOptimizer(
    context: Context,
    private val maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
    private val jpegQuality: Int = DEFAULT_JPEG_QUALITY,
) {
    private val appContext = context.applicationContext

    /**
     * Produces a new optimized image file from [croppedUri].
     * The original cropped file is never overwritten.
     */
    suspend fun optimize(croppedUri: Uri): Uri = withContext(Dispatchers.IO) {
        val mimeType = appContext.contentResolver.getType(croppedUri)
            ?: guessMimeFromUri(croppedUri)
        val bounds = decodeBounds(croppedUri)
            ?: error("Unable to read image bounds: $croppedUri")

        val orientedSize = orientedDimensions(croppedUri, bounds.width, bounds.height)
        val needsResize = max(orientedSize.width, orientedSize.height) > maxDimensionPx
        val isJpeg = mimeType.equals(MIME_JPEG, ignoreCase = true) ||
            mimeType.equals(MIME_JPG, ignoreCase = true) ||
            croppedUri.path?.endsWith(".jpg", ignoreCase = true) == true ||
            croppedUri.path?.endsWith(".jpeg", ignoreCase = true) == true

        // Already within size budget and JPEG → copy bytes (no generation loss).
        if (!needsResize && isJpeg) {
            return@withContext copyToOptimizedFile(croppedUri)
        }

        val source = decodeOrientedBitmap(croppedUri)
            ?: error("Unable to decode image: $croppedUri")

        var scaled: Bitmap? = null
        try {
            val toEncode = if (needsResize) {
                resizeMaintainingAspect(source, maxDimensionPx).also { scaled = it }
            } else {
                source
            }
            writeJpeg(toEncode)
        } finally {
            scaled?.let { if (it !== source) it.recycle() }
            source.recycle()
        }
    }

    private fun copyToOptimizedFile(sourceUri: Uri): Uri {
        val outFile = newOptimizedFile(extension = "jpg")
        appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to open image for copy: $sourceUri")
        return Uri.fromFile(outFile)
    }

    private fun writeJpeg(bitmap: Bitmap): Uri {
        val outFile = newOptimizedFile(extension = "jpg")
        FileOutputStream(outFile).use { fos ->
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, fos)
            if (!ok) error("JPEG compress failed")
        }
        return Uri.fromFile(outFile)
    }

    private fun newOptimizedFile(extension: String): File {
        return File(
            appContext.cacheDir,
            "optimized_${System.currentTimeMillis()}.$extension",
        )
    }

    private fun decodeBounds(uri: Uri): ImageSize? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        } ?: return null
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return ImageSize(options.outWidth, options.outHeight)
    }

    private fun decodeOrientedBitmap(uri: Uri): Bitmap? {
        val bounds = decodeBounds(uri) ?: return null
        val sampleSize = calculateInSampleSize(
            width = bounds.width,
            height = bounds.height,
            maxDimension = maxDimensionPx * 2,
        )
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        } ?: return null

        val orientation = readExifOrientation(uri)
        return applyExifOrientation(decoded, orientation)
    }

    private fun readExifOrientation(uri: Uri): Int {
        return try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun orientedDimensions(uri: Uri, width: Int, height: Int): ImageSize {
        return when (readExifOrientation(uri)) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE,
            -> ImageSize(height, width)
            else -> ImageSize(width, height)
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (oriented !== bitmap) {
            bitmap.recycle()
        }
        return oriented
    }

    private fun resizeMaintainingAspect(source: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxDimension) return source
        val scale = maxDimension.toFloat() / longest.toFloat()
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        while (max(width / inSampleSize, height / inSampleSize) > maxDimension) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun guessMimeFromUri(uri: Uri): String? {
        val path = uri.path?.lowercase() ?: return null
        return when {
            path.endsWith(".png") -> MIME_PNG
            path.endsWith(".webp") -> MIME_WEBP
            path.endsWith(".heic") || path.endsWith(".heif") -> MIME_HEIC
            path.endsWith(".jpg") || path.endsWith(".jpeg") -> MIME_JPEG
            else -> null
        }
    }

    /**
     * Reserved for future multi-format output (JPEG / PNG / HEIC).
     * This phase always writes JPEG when encoding is required.
     */
    enum class OutputFormat {
        JPEG,
        // PNG,
        // HEIC,
    }

    private data class ImageSize(val width: Int, val height: Int)

    companion object {
        const val DEFAULT_MAX_DIMENSION_PX: Int = 1080
        const val DEFAULT_JPEG_QUALITY: Int = 92

        private const val MIME_JPEG = "image/jpeg"
        private const val MIME_JPG = "image/jpg"
        private const val MIME_PNG = "image/png"
        private const val MIME_WEBP = "image/webp"
        private const val MIME_HEIC = "image/heic"
    }
}
