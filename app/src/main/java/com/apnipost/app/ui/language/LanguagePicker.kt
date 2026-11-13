package com.apnipost.app.ui.language

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.apnipost.app.R
import com.apnipost.app.core.i18n.AppLanguage
import com.apnipost.app.core.i18n.LANGUAGE_COVER_FADE_MS
import com.apnipost.app.core.i18n.LANGUAGE_COVER_HOLD_MS
import com.apnipost.app.core.i18n.localizedContextForTag
import com.apnipost.app.core.i18n.shouldShowLanguageSwitchCover
import kotlinx.coroutines.delay

/**
 * Child screens register a cover color upward into [LanguageChangeFade]
 * (CompositionLocals only flow down, so Auth uses this setter).
 */
val LocalLanguageCoverColorSetter = compositionLocalOf<(Color?) -> Unit> { {} }

/**
 * Wraps the app root. Provides localized [LocalConfiguration] only —
 * Activity stays [LocalContext] for ActivityResult / Cashfree.
 *
 * Root is transparent so the theme splash blue window shows through SplashScreen.
 * Cover paints only during a real language switch, then snaps off.
 */
@Composable
fun LanguageChangeFade(
    content: @Composable () -> Unit,
) {
    val tag = AppLanguage.currentTag()
    val activityContext = LocalContext.current
    val localized = remember(tag, activityContext) {
        localizedContextForTag(activityContext, tag)
    }

    var isFirstComposition by remember { mutableStateOf(true) }
    var previousTag by remember { mutableStateOf<String?>(null) }
    var coverAlpha by remember { mutableFloatStateOf(0f) }
    var coverOverride by remember { mutableStateOf<Color?>(null) }
    val defaultCover = colorResource(R.color.window_background)
    val coverColor = coverOverride ?: defaultCover
    val setCoverOverride = remember<(Color?) -> Unit> { { coverOverride = it } }

    LaunchedEffect(tag) {
        val showCover = shouldShowLanguageSwitchCover(
            isFirstComposition = isFirstComposition,
            previousTag = previousTag,
            newTag = tag,
        )
        isFirstComposition = false
        previousTag = tag
        if (!showCover) return@LaunchedEffect

        coverAlpha = 1f
        delay(LANGUAGE_COVER_HOLD_MS)
        if (LANGUAGE_COVER_FADE_MS > 0L) {
            val steps = 8
            val stepMs = LANGUAGE_COVER_FADE_MS / steps
            for (i in 1..steps) {
                coverAlpha = 1f - (i / steps.toFloat())
                delay(stepMs)
            }
        }
        coverAlpha = 0f
    }

    CompositionLocalProvider(
        LocalConfiguration provides localized.resources.configuration,
        LocalLanguageCoverColorSetter provides setCoverOverride,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            if (coverAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(coverColor.copy(alpha = coverAlpha))
                        .zIndex(10f),
                )
            }
        }
    }
}

/** Registers [color] as the language-switch cover while this screen is composed. */
@Composable
fun RememberLanguageCoverColor(color: Color) {
    val setter = LocalLanguageCoverColorSetter.current
    DisposableEffect(color, setter) {
        setter(color)
        onDispose { setter(null) }
    }
}

/** Compact EN | हिं control for the auth hero. */
@Composable
fun LoginLanguageButton(
    modifier: Modifier = Modifier,
) {
    val selected = AppLanguage.currentTag()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LanguageSegment(
            label = stringResource(R.string.language_english_short),
            selected = selected == AppLanguage.ENGLISH,
            onClick = { AppLanguage.apply(AppLanguage.ENGLISH) },
        )
        LanguageSegment(
            label = stringResource(R.string.language_hindi_short),
            selected = selected == AppLanguage.HINDI,
            onClick = { AppLanguage.apply(AppLanguage.HINDI) },
        )
    }
}

@Composable
private fun LanguageSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) Color.White.copy(alpha = 0.95f) else Color.Transparent
    val fg = if (selected) Color(0xFF0F3D9E) else Color.White
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selected = AppLanguage.currentTag()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.language_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.language_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))

            LanguageSheetRow(
                label = stringResource(R.string.language_english),
                selected = selected == AppLanguage.ENGLISH,
                onClick = {
                    AppLanguage.apply(AppLanguage.ENGLISH)
                    onDismiss()
                },
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            LanguageSheetRow(
                label = stringResource(R.string.language_hindi),
                selected = selected == AppLanguage.HINDI,
                onClick = {
                    AppLanguage.apply(AppLanguage.HINDI)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun LanguageSheetRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
