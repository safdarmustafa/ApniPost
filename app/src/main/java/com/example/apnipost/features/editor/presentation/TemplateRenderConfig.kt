package com.example.apnipost.features.editor.presentation

/**
 * Metadata describing how a template is personalized: where the user's photo
 * and name are placed, and how they are styled.
 *
 * All positions/sizes are fractions of the square canvas size (0f..1f), so the
 * same config renders correctly at any resolution. Colors are packed ARGB and
 * font weight is a numeric weight (100..900) so this model can later be
 * deserialized directly from Supabase without changes.
 */
data class TemplateRenderConfig(
    val photoXPercent: Float,
    val photoYPercent: Float,
    val photoSizePercent: Float,
    val photoShape: PhotoShape,
    val photoBorderWidthPercent: Float,
    val photoBorderColor: Long,
    val nameXPercent: Float,
    val nameYPercent: Float,
    val fontSizePercent: Float,
    val fontColor: Long,
    val fontWeight: Int,
) {
    companion object {
        val Default = TemplateRenderConfig(
            photoXPercent = 0.5f,
            photoYPercent = 0.415f,
            photoSizePercent = 0.22f,
            photoShape = PhotoShape.CIRCLE,
            photoBorderWidthPercent = 0.012f,
            photoBorderColor = 0xFFFFFFFF,
            nameXPercent = 0.5f,
            nameYPercent = 0.561f,
            fontSizePercent = 0.055f,
            fontColor = 0xFFFFFFFF,
            fontWeight = 700,
        )
    }
}

enum class PhotoShape {
    CIRCLE,
    ROUNDED_SQUARE,
    SQUARE,
}
