package com.apnipost.app.features.home.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.apnipost.app.R
import com.apnipost.app.features.editor.presentation.centerCropToSquare
import com.apnipost.app.features.editor.presentation.decodeProfile
import com.apnipost.app.features.editor.presentation.drawCenterCrop
import com.apnipost.app.features.editor.presentation.typefaceForWeight
import com.apnipost.app.features.home.data.model.MediaType
import kotlin.math.roundToInt

private const val ExportWidthPx = 1080

/**
 * Design values for the personalized post template. [PostTemplateCard] is the
 * only consumer — the exporter never hardcodes positions, it replays what the
 * card actually measured.
 */
object PostTemplateDesign {
    const val HeightFactor = 1.25f
    val PhotoSize = 100.dp
    val BadgePadding = 12.dp
    val BadgeMaxWidth = 128.dp
    val NameSpacing = 6.dp
    val PhotoBorderWidth = 2.dp
    val PhotoBorderColor = Color.White
    val NameColor = Color.White
    val NameFontSize = 14.sp
}

/**
 * The placement [PostTemplateCard] resolved on screen, expressed as fractions of
 * the card width so it can be replayed onto a bitmap of any resolution.
 *
 * This is measured, never authored: it is the single bridge between the Home
 * preview and the downloaded / shared image.
 */
data class PostTemplateGeometry(
    val heightFactor: Float,
    val photoLeft: Float,
    val photoTop: Float,
    val photoSize: Float,
    val photoBorderWidth: Float,
    val photoBorderColorArgb: Int,
    val nameCenterX: Float,
    val nameBaselineY: Float,
    val nameMaxWidth: Float,
    val nameFontSize: Float,
    val nameLetterSpacingEm: Float,
    val nameFontWeight: Int,
    val nameColorArgb: Int,
)

/**
 * The one and only personalized template layout: the Home preview renders it,
 * and Download / Share replay the geometry it reports via [onGeometryMeasured].
 *
 * Media area is dynamic (image / video / gif); overlay chrome is unchanged.
 */
@Composable
fun PostTemplateCard(
    templateImageUrl: String,
    localPhotoUri: Uri?,
    remoteProfilePhotoModel: Any,
    onRemoteProfilePhotoLoaded: () -> Unit,
    displayName: String,
    onGeometryMeasured: (PostTemplateGeometry) -> Unit,
    modifier: Modifier = Modifier,
    mediaType: String = MediaType.IMAGE,
    isActive: Boolean = true,
) {
    val density = LocalDensity.current
    var cardCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var photoCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var nameCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var nameLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    LaunchedEffect(cardCoordinates, photoCoordinates, nameCoordinates, nameLayout, density) {
        val geometry = measurePostTemplateGeometry(
            card = cardCoordinates ?: return@LaunchedEffect,
            photo = photoCoordinates ?: return@LaunchedEffect,
            name = nameCoordinates ?: return@LaunchedEffect,
            nameLayout = nameLayout ?: return@LaunchedEffect,
            density = density,
        ) ?: return@LaunchedEffect
        onGeometryMeasured(geometry)
    }

    Box(
        modifier = modifier
            .background(Color(0xFFF2F4F8))
            .clipToBounds()
            .onGloballyPositioned { cardCoordinates = it },
    ) {
        TemplateMediaRenderer(
            mediaUrl = templateImageUrl,
            mediaType = mediaType,
            isActive = isActive,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = PostTemplateDesign.BadgePadding,
                    bottom = PostTemplateDesign.BadgePadding,
                )
                .widthIn(max = PostTemplateDesign.BadgeMaxWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PostTemplateDesign.NameSpacing),
        ) {
            ProfileAvatar(
                localPhotoUri = localPhotoUri,
                remotePhotoModel = remoteProfilePhotoModel,
                onRemotePhotoLoaded = onRemoteProfilePhotoLoaded,
                contentDescription = stringResource(R.string.home_profile_content_description),
                modifier = Modifier
                    .size(PostTemplateDesign.PhotoSize)
                    .clip(CircleShape)
                    .border(
                        width = PostTemplateDesign.PhotoBorderWidth,
                        color = PostTemplateDesign.PhotoBorderColor,
                        shape = CircleShape,
                    )
                    .onGloballyPositioned { photoCoordinates = it },
            )
            Text(
                text = displayName,
                color = PostTemplateDesign.NameColor,
                fontSize = PostTemplateDesign.NameFontSize,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { nameLayout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { nameCoordinates = it },
            )
        }
    }
}

/**
 * Avatar that keeps [localPhotoUri] painted on top of [remotePhotoModel] until
 * Coil reports the remote image as decoded, then hands ownership back to the
 * session URL via [onRemotePhotoLoaded]. Both layers are the same size, so the
 * swap is a no-op visually.
 */
@Composable
internal fun ProfileAvatar(
    localPhotoUri: Uri?,
    remotePhotoModel: Any,
    onRemotePhotoLoaded: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        AsyncImage(
            model = remotePhotoModel,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            onState = { state ->
                if (state is AsyncImagePainter.State.Success) {
                    onRemotePhotoLoaded()
                }
            },
            contentScale = ContentScale.Crop,
        )

        if (localPhotoUri != null) {
            AsyncImage(
                model = localPhotoUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

private fun measurePostTemplateGeometry(
    card: LayoutCoordinates,
    photo: LayoutCoordinates,
    name: LayoutCoordinates,
    nameLayout: TextLayoutResult,
    density: Density,
): PostTemplateGeometry? {
    if (!card.isAttached || !photo.isAttached || !name.isAttached) return null
    val cardWidth = card.size.width.toFloat()
    val cardHeight = card.size.height.toFloat()
    if (cardWidth <= 0f || cardHeight <= 0f) return null

    val photoOffset = card.localPositionOf(photo, Offset.Zero)
    val nameOffset = card.localPositionOf(name, Offset.Zero)
    val style = nameLayout.layoutInput.style
    val fontSizePx = with(density) {
        if (style.fontSize.isSp) style.fontSize.toPx() else PostTemplateDesign.NameFontSize.toPx()
    }
    val letterSpacingPx = with(density) {
        if (style.letterSpacing.isSp) style.letterSpacing.toPx() else 0f
    }

    return PostTemplateGeometry(
        heightFactor = cardHeight / cardWidth,
        photoLeft = photoOffset.x / cardWidth,
        photoTop = photoOffset.y / cardWidth,
        photoSize = photo.size.width / cardWidth,
        photoBorderWidth = with(density) { PostTemplateDesign.PhotoBorderWidth.toPx() } / cardWidth,
        photoBorderColorArgb = PostTemplateDesign.PhotoBorderColor.toArgb(),
        nameCenterX = (nameOffset.x + name.size.width / 2f) / cardWidth,
        nameBaselineY = (nameOffset.y + nameLayout.firstBaseline) / cardWidth,
        nameMaxWidth = name.size.width / cardWidth,
        nameFontSize = fontSizePx / cardWidth,
        nameLetterSpacingEm = if (fontSizePx > 0f) letterSpacingPx / fontSizePx else 0f,
        nameFontWeight = style.fontWeight?.weight ?: FontWeight.SemiBold.weight,
        nameColorArgb = PostTemplateDesign.NameColor.toArgb(),
    )
}

/** Export canvas width used by image / video / GIF template exports. */
internal const val PostTemplateExportWidthPx = ExportWidthPx

/**
 * Off-screen export of [PostTemplateCard] for Download and Share.
 *
 * Every position comes from [geometry], which the on-screen card measured, so
 * the exported image is a scaled copy of the Home preview rather than a second
 * layout implementation.
 *
 * Images load through Coil (disk-cached from the preview, downsampled to the
 * export size) so a tap needs no re-download and never decodes full resolution.
 * Throws when the template image cannot be loaded rather than exporting a blank.
 */
suspend fun renderPostTemplateBitmap(
    context: Context,
    templateImageUrl: String,
    profileImageModel: Any,
    displayName: String,
    geometry: PostTemplateGeometry,
    width: Int = ExportWidthPx,
): Bitmap {
    val canvasWidth = width.toFloat()
    val canvasHeight = (canvasWidth * geometry.heightFactor).roundToInt()

    val template = loadExportTemplateBitmap(
        context = context,
        url = templateImageUrl,
        width = width,
        height = canvasHeight,
    ) ?: error("Unable to load template image")
    val profile = loadExportProfileBitmap(context, profileImageModel)

    try {
        val output = Bitmap.createBitmap(width, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        drawCenterCrop(canvas, template, canvasWidth, canvasHeight.toFloat())
        drawPostTemplateOverlay(
            canvas = canvas,
            canvasWidth = canvasWidth,
            geometry = geometry,
            context = context,
            profileImageModel = profileImageModel,
            displayName = displayName,
            preloadedProfile = profile,
            profilePreloaded = true,
        )
        return output
    } finally {
        template.recycle()
        profile?.recycle()
    }
}

/**
 * Transparent overlay only (profile photo + name) using the measured geometry from
 * [PostTemplateCard]. Reused by image bitmap export and video / GIF burn-in.
 */
internal suspend fun renderPostTemplateOverlayBitmap(
    context: Context,
    profileImageModel: Any,
    displayName: String,
    geometry: PostTemplateGeometry,
    width: Int = ExportWidthPx,
): Bitmap {
    val canvasWidth = width.toFloat()
    val canvasHeight = (canvasWidth * geometry.heightFactor).roundToInt()
    val profile = loadExportProfileBitmap(context, profileImageModel)
    try {
        val output = Bitmap.createBitmap(width, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        drawPostTemplateOverlay(
            canvas = canvas,
            canvasWidth = canvasWidth,
            geometry = geometry,
            context = context,
            profileImageModel = profileImageModel,
            displayName = displayName,
            preloadedProfile = profile,
            profilePreloaded = true,
        )
        return output
    } finally {
        profile?.recycle()
    }
}

/**
 * Draws the existing template chrome onto [canvas]. Not a second template —
 * same photo / name math as [renderPostTemplateBitmap].
 */
internal fun drawPostTemplateOverlay(
    canvas: Canvas,
    canvasWidth: Float,
    geometry: PostTemplateGeometry,
    context: Context,
    profileImageModel: Any,
    displayName: String,
    preloadedProfile: Bitmap? = null,
    profilePreloaded: Boolean = preloadedProfile != null,
) {
    val photoSize = canvasWidth * geometry.photoSize
    val photoLeft = canvasWidth * geometry.photoLeft
    val photoTop = canvasWidth * geometry.photoTop
    val photoRect = RectF(photoLeft, photoTop, photoLeft + photoSize, photoTop + photoSize)
    // Caller owns [preloadedProfile]; only recycle what is decoded here. When the
    // caller already tried loading, a null result means "no photo", not "decode".
    val profile = if (profilePreloaded) {
        preloadedProfile
    } else {
        decodeProfile(context, profileImageModel)
    }
    if (profile != null) {
        drawCircularPhoto(
            canvas = canvas,
            profile = profile,
            dest = photoRect,
            borderWidth = canvasWidth * geometry.photoBorderWidth,
            borderColor = geometry.photoBorderColorArgb,
        )
        if (profile !== preloadedProfile) profile.recycle()
    }

    val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = geometry.nameColorArgb
        textSize = canvasWidth * geometry.nameFontSize
        letterSpacing = geometry.nameLetterSpacingEm
        typeface = typefaceForWeight(geometry.nameFontWeight)
        textAlign = Paint.Align.CENTER
    }
    val name = TextUtils.ellipsize(
        displayName,
        textPaint,
        canvasWidth * geometry.nameMaxWidth,
        TextUtils.TruncateAt.END,
    ).toString()
    canvas.drawText(
        name,
        canvasWidth * geometry.nameCenterX,
        canvasWidth * geometry.nameBaselineY,
        textPaint,
    )
}

private fun drawCircularPhoto(
    canvas: Canvas,
    profile: Bitmap,
    dest: RectF,
    borderWidth: Float,
    borderColor: Int,
) {
    val cropped = centerCropToSquare(profile)
    val shader = BitmapShader(cropped, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        val scale = dest.width() / cropped.width
        setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(dest.left, dest.top)
            },
        )
    }
    canvas.drawOval(
        dest,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isFilterBitmap = true
            this.shader = shader
        },
    )
    if (cropped !== profile) cropped.recycle()

    if (borderWidth > 0f) {
        canvas.drawCircle(
            dest.centerX(),
            dest.centerY(),
            dest.width() / 2f - borderWidth / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = borderWidth
                color = borderColor
            },
        )
    }
}
