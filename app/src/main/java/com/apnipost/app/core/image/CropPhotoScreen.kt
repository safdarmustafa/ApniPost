package com.apnipost.app.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.apnipost.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Fullscreen circular crop after gallery (or camera) selection.
 * Cancel keeps the previous photo; Choose writes a cropped file Uri.
 * Shared by Home and Edit Profile — no upload or session updates.
 */
@Composable
fun CropPhotoScreen(
    sourceUri: Uri,
    onCancel: () -> Unit,
    onChoose: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceDimensions = remember(sourceUri) {
        decodeImageBounds(context, sourceUri)
    }
    // NaN until workspace size is known; then start at minScale (fully zoomed out).
    var scale by remember { mutableFloatStateOf(Float.NaN) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var isSaving by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = {
            if (!isSaving) onCancel()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val density = LocalDensity.current
            val containerW = constraints.maxWidth.toFloat()
            val containerH = constraints.maxHeight.toFloat()
            val cropDiameterPx = with(density) {
                val shorterSide = if (maxWidth < maxHeight) maxWidth else maxHeight
                minOf((shorterSide * 0.75f).toPx(), 320.dp.toPx())
            }
            val sourceW = sourceDimensions.first
            val sourceH = sourceDimensions.second
            val fitScale = min(containerW / sourceW, containerH / sourceH)
            val fittedW = sourceW * fitScale
            val fittedH = sourceH * fitScale
            val minScale = max(cropDiameterPx / fittedW, cropDiameterPx / fittedH)
            val activeScale = if (scale.isNaN()) minScale else scale

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cropDiameterPx, containerW, containerH) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val currentScale = if (scale.isNaN()) minScale else scale
                            val newScale = (currentScale * zoom).coerceIn(minScale, 5f)
                            val proposedOffset = offset + pan
                            val maxOffsetX = (fittedW * newScale) / 2f - cropDiameterPx / 2f
                            val maxOffsetY = (fittedH * newScale) / 2f - cropDiameterPx / 2f
                            scale = newScale
                            offset = Offset(
                                x = proposedOffset.x.coerceIn(-maxOffsetX, maxOffsetX),
                                y = proposedOffset.y.coerceIn(-maxOffsetY, maxOffsetY),
                            )
                        }
                    },
            ) {
                AsyncImage(
                    model = sourceUri,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = activeScale
                            scaleY = activeScale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val hole = Path().apply {
                        addOval(
                            Rect(
                                left = (size.width - cropDiameterPx) / 2f,
                                top = (size.height - cropDiameterPx) / 2f,
                                right = (size.width + cropDiameterPx) / 2f,
                                bottom = (size.height + cropDiameterPx) / 2f,
                            ),
                        )
                    }
                    clipPath(hole, clipOp = ClipOp.Difference) {
                        drawRect(Color.Black.copy(alpha = 0.55f))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.crop_cancel))
                }
                Button(
                    onClick = {
                        if (isSaving) return@Button
                        isSaving = true
                        scope.launch {
                            val cropped = cropToFile(
                                context = context,
                                sourceUri = sourceUri,
                                scale = activeScale,
                                offset = offset,
                                containerW = containerW,
                                containerH = containerH,
                                cropDiameterPx = cropDiameterPx,
                            )
                            isSaving = false
                            if (cropped != null) {
                                onChoose(cropped)
                            } else {
                                onCancel()
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.crop_choose))
                }
            }
        }
    }
}

private suspend fun cropToFile(
    context: Context,
    sourceUri: Uri,
    scale: Float,
    offset: Offset,
    containerW: Float,
    containerH: Float,
    cropDiameterPx: Float,
): Uri? = withContext(Dispatchers.IO) {
    val original = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
        BitmapFactory.decodeStream(stream)
    } ?: return@withContext null

    val bmpW = original.width.toFloat()
    val bmpH = original.height.toFloat()
    val fitScale = min(containerW / bmpW, containerH / bmpH)
    val displayedW = bmpW * fitScale
    val displayedH = bmpH * fitScale
    val baseLeft = (containerW - displayedW) / 2f
    val baseTop = (containerH - displayedH) / 2f
    val centerX = containerW / 2f
    val centerY = containerH / 2f

    fun viewToBitmap(vx: Float, vy: Float): Pair<Float, Float> {
        val untranslatedX = vx - offset.x
        val untranslatedY = vy - offset.y
        val unscaledX = (untranslatedX - centerX) / scale + centerX
        val unscaledY = (untranslatedY - centerY) / scale + centerY
        val bmpX = (unscaledX - baseLeft) / fitScale
        val bmpY = (unscaledY - baseTop) / fitScale
        return bmpX to bmpY
    }

    val cropLeft = centerX - cropDiameterPx / 2f
    val cropTop = centerY - cropDiameterPx / 2f
    val (x0, y0) = viewToBitmap(cropLeft, cropTop)
    val (x1, y1) = viewToBitmap(cropLeft + cropDiameterPx, cropTop + cropDiameterPx)

    val left = min(x0, x1).toInt().coerceIn(0, original.width - 1)
    val top = min(y0, y1).toInt().coerceIn(0, original.height - 1)
    val right = max(x0, x1).toInt().coerceIn(left + 1, original.width)
    val bottom = max(y0, y1).toInt().coerceIn(top + 1, original.height)

    val side = min(right - left, bottom - top)
    if (side <= 0) {
        original.recycle()
        return@withContext null
    }

    val cropped = Bitmap.createBitmap(original, left, top, side, side)
    if (cropped != original) {
        original.recycle()
    }

    val outSize = 512
    val output = Bitmap.createScaledBitmap(cropped, outSize, outSize, true)
    if (output != cropped) {
        cropped.recycle()
    }

    val file = File(context.cacheDir, "cropped_profile_${System.currentTimeMillis()}.jpg")
    FileOutputStream(file).use { fos ->
        output.compress(Bitmap.CompressFormat.JPEG, 92, fos)
    }
    output.recycle()
    Uri.fromFile(file)
}

private fun decodeImageBounds(context: Context, sourceUri: Uri): Pair<Float, Float> {
    val options = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    context.contentResolver.openInputStream(sourceUri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, options)
    }
    val width = options.outWidth.takeIf { it > 0 }?.toFloat() ?: 1f
    val height = options.outHeight.takeIf { it > 0 }?.toFloat() ?: 1f
    return width to height
}
