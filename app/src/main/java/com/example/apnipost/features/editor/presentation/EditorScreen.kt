package com.example.apnipost.features.editor.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.apnipost.R
import com.example.apnipost.core.image.rememberProfilePhotoModel
import com.example.apnipost.core.theme.ApniPostTheme
import kotlin.math.roundToInt

/**
 * Internal rendering engine for a personalized template.
 * Not a user-facing editor screen — used on Home cards only.
 *
 * Inputs: background template, user photo, user name, and a
 * [TemplateRenderConfig] that fully drives placement and styling.
 * The engine contains no hardcoded offsets, sizes, or positions.
 *
 * [profileImageModel] is a Coil model — typically a [android.net.Uri] for a
 * gallery selection, or a drawable res id (e.g. [R.drawable.profile_dummy]).
 */
@Composable
fun EditorPreview(
    templateImageRes: Int,
    profileImageModel: Any,
    displayName: String,
    renderConfig: TemplateRenderConfig,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val canvasSize = maxWidth
        val photoSize = canvasSize * renderConfig.photoSizePercent
        val photoBorder = canvasSize * renderConfig.photoBorderWidthPercent
        val photoX = canvasSize * renderConfig.photoXPercent - photoSize / 2
        val photoY = canvasSize * renderConfig.photoYPercent - photoSize / 2
        val nameX = canvasSize * renderConfig.nameXPercent
        val nameY = canvasSize * renderConfig.nameYPercent
        val fontSize = (canvasSize * renderConfig.fontSizePercent).value.sp
        val photoShape = renderConfig.photoShape.toComposeShape(photoSize.value)

        Image(
            painter = painterResource(templateImageRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )

        AsyncImage(
            model = rememberProfilePhotoModel(profileImageModel),
            contentDescription = "Profile photo",
            modifier = Modifier
                .offset(x = photoX, y = photoY)
                .size(photoSize)
                .clip(photoShape)
                .border(
                    width = photoBorder,
                    color = Color(renderConfig.photoBorderColor),
                    shape = photoShape,
                ),
            contentScale = ContentScale.Crop,
        )

        Layout(
            content = {
                Text(
                    text = displayName,
                    color = Color(renderConfig.fontColor),
                    fontSize = fontSize,
                    fontWeight = FontWeight(renderConfig.fontWeight),
                    textAlign = TextAlign.Center,
                )
            },
        ) { measurables, constraints ->
            val placeable = measurables.first().measure(
                constraints.copy(minWidth = 0, minHeight = 0),
            )
            val x = (nameX.toPx() - placeable.width / 2f).roundToInt()
            val y = nameY.toPx().roundToInt()
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(x, y)
            }
        }
    }
}

private fun PhotoShape.toComposeShape(photoSizeDp: Float): Shape = when (this) {
    PhotoShape.CIRCLE -> CircleShape
    PhotoShape.ROUNDED_SQUARE -> RoundedCornerShape((photoSizeDp * 0.15f).dp)
    PhotoShape.SQUARE -> RoundedCornerShape(0.dp)
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun EditorPreviewPreview() {
    ApniPostTheme {
        EditorPreview(
            templateImageRes = R.drawable.template_independence_1,
            profileImageModel = R.drawable.profile_dummy,
            displayName = "Saif Raza",
            renderConfig = TemplateRenderConfig.Default,
        )
    }
}
