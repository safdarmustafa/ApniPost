package com.example.apnipost.features.editor.presentation

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.net.URL
import kotlin.math.min

private const val ExportSizePx = 1080

/**
 * Off-screen export using the same [TemplateRenderConfig] metadata as [EditorPreview].
 * Does not capture UI — draws directly to a bitmap.
 */
fun renderTemplateBitmap(
    context: Context,
    templateImageRes: Int,
    profileImageModel: Any,
    displayName: String,
    renderConfig: TemplateRenderConfig,
    size: Int = ExportSizePx,
): Bitmap {
    val templateBitmap = decodeResource(context, templateImageRes)
    return renderTemplateBitmap(
        context = context,
        templateBitmap = templateBitmap,
        profileImageModel = profileImageModel,
        displayName = displayName,
        renderConfig = renderConfig,
        size = size,
    )
}

private fun renderTemplateBitmap(
    context: Context,
    templateBitmap: Bitmap?,
    profileImageModel: Any,
    displayName: String,
    renderConfig: TemplateRenderConfig,
    size: Int,
): Bitmap {
    val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)

    if (templateBitmap == null) {
        canvas.drawColor(0xFF888888.toInt())
        return output
    }
    drawCenterCrop(canvas, templateBitmap, size.toFloat(), size.toFloat())
    templateBitmap.recycle()

    val photoSize = size * renderConfig.photoSizePercent
    val photoLeft = size * renderConfig.photoXPercent - photoSize / 2f
    val photoTop = size * renderConfig.photoYPercent - photoSize / 2f
    val photoRect = RectF(photoLeft, photoTop, photoLeft + photoSize, photoTop + photoSize)

    val profileBitmap = decodeProfile(context, profileImageModel)
    if (profileBitmap != null) {
        drawProfilePhoto(canvas, profileBitmap, photoRect, renderConfig, size)
        profileBitmap.recycle()
    }

    val nameX = size * renderConfig.nameXPercent
    val nameY = size * renderConfig.nameYPercent
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = renderConfig.fontColor.toInt()
        textSize = size * renderConfig.fontSizePercent
        typeface = typefaceForWeight(renderConfig.fontWeight)
        textAlign = Paint.Align.CENTER
    }
    // Match EditorPreview: place text top at nameY (not baseline).
    val textBaseline = nameY - textPaint.fontMetrics.ascent
    canvas.drawText(displayName, nameX, textBaseline, textPaint)

    return output
}

fun saveBitmapToMediaStore(context: Context, bitmap: Bitmap, displayName: String): Uri {
    val resolver = context.contentResolver
    val fileName = "$displayName.jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/ApniPost",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }

    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }

    val uri = resolver.insert(collection, values)
        ?: error("Unable to create MediaStore entry")

    try {
        resolver.openOutputStream(uri)?.use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                error("Unable to compress bitmap")
            }
        } ?: error("Unable to open MediaStore output stream")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
    } catch (t: Throwable) {
        resolver.delete(uri, null, null)
        throw t
    }

    return uri
}

internal fun typefaceForWeight(weight: Int): Typeface {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(Typeface.DEFAULT, weight, false)
    } else if (weight >= 600) {
        Typeface.DEFAULT_BOLD
    } else {
        Typeface.DEFAULT
    }
}

internal fun decodeProfile(context: Context, model: Any): Bitmap? = when (model) {
    is Int -> decodeResource(context, model)
    is Uri -> decodeProfileUri(context, model)
    is String -> runCatching { decodeProfileUri(context, Uri.parse(model)) }.getOrNull()
    else -> null
}

private fun decodeProfileUri(context: Context, uri: Uri): Bitmap? {
    return try {
        when (uri.scheme?.lowercase()) {
            "http", "https" -> {
                URL(uri.toString()).openStream().use { BitmapFactory.decodeStream(it) }
            }
            "file" -> {
                val path = uri.path ?: return null
                File(path).takeIf { it.exists() }?.inputStream()?.use { BitmapFactory.decodeStream(it) }
            }
            else -> {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun decodeResource(context: Context, resId: Int): Bitmap? {
    return BitmapFactory.decodeResource(context.resources, resId)
}

internal fun decodeRemoteUrl(url: String): Bitmap? {
    return try {
        URL(url).openStream().use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) {
        null
    }
}

internal fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, width: Float, height: Float) {
    val bmpW = bitmap.width.toFloat()
    val bmpH = bitmap.height.toFloat()
    val scale = maxOf(width / bmpW, height / bmpH)
    val scaledW = bmpW * scale
    val scaledH = bmpH * scale
    val left = (width - scaledW) / 2f
    val top = (height - scaledH) / 2f
    val dest = RectF(left, top, left + scaledW, top + scaledH)
    canvas.drawBitmap(bitmap, null, dest, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
}

private fun drawProfilePhoto(
    canvas: Canvas,
    profile: Bitmap,
    dest: RectF,
    config: TemplateRenderConfig,
    canvasSize: Int,
) {
    val borderWidth = canvasSize * config.photoBorderWidthPercent
    val save = canvas.save()

    val clipPath = android.graphics.Path().apply {
        when (config.photoShape) {
            PhotoShape.CIRCLE -> addOval(dest, android.graphics.Path.Direction.CW)
            PhotoShape.SQUARE -> addRect(dest, android.graphics.Path.Direction.CW)
            PhotoShape.ROUNDED_SQUARE -> {
                val radius = dest.width() * 0.15f
                addRoundRect(dest, radius, radius, android.graphics.Path.Direction.CW)
            }
        }
    }
    canvas.clipPath(clipPath)

    val cropped = centerCropToSquare(profile)
    canvas.drawBitmap(cropped, null, dest, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    if (cropped != profile) cropped.recycle()

    canvas.restoreToCount(save)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = borderWidth
        color = config.photoBorderColor.toInt()
    }
    when (config.photoShape) {
        PhotoShape.CIRCLE -> canvas.drawOval(dest, borderPaint)
        PhotoShape.SQUARE -> canvas.drawRect(dest, borderPaint)
        PhotoShape.ROUNDED_SQUARE -> {
            val radius = dest.width() * 0.15f
            canvas.drawRoundRect(dest, radius, radius, borderPaint)
        }
    }
}

internal fun centerCropToSquare(source: Bitmap): Bitmap {
    val side = min(source.width, source.height)
    val x = (source.width - side) / 2
    val y = (source.height - side) / 2
    return Bitmap.createBitmap(source, x, y, side, side)
}
