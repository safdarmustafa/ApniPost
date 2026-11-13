package com.apnipost.app.features.auth.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apnipost.app.R
import com.apnipost.app.core.theme.AuthGradientBottom
import com.apnipost.app.core.theme.AuthGradientTop
import com.apnipost.app.core.theme.AuthSheet
import com.apnipost.app.core.theme.AuthTextMuted
import com.apnipost.app.core.theme.AuthTextPrimary
import com.apnipost.app.ui.language.RememberLanguageCoverColor

internal val AuthSheetTopRadius = 32.dp
internal val AuthHorizontalPadding = 24.dp
internal val AuthContentMaxWidth = 420.dp

/**
 * Shared auth chrome used by Login and OTP:
 * gradient hero + language chip + feature card + tagline + white bottom sheet.
 *
 * Registers brand-blue language cover so EN|हिं toggles cover blue→blue
 * instead of flashing white/black over the hero.
 */
@Composable
fun AuthScreenScaffold(
    onLanguageClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLanguageChip: Boolean = true,
    bottomSheetContent: @Composable ColumnScope.() -> Unit,
) {
    RememberLanguageCoverColor(colorResource(R.color.splash_background))
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(AuthGradientTop, AuthGradientBottom),
                ),
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AuthHeroSection(
                onLanguageClick = onLanguageClick,
                showLanguageChip = showLanguageChip,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )

            AuthBottomSheet(
                modifier = Modifier.fillMaxWidth(),
                content = bottomSheetContent,
            )
        }
    }
}

@Composable
private fun AuthBottomSheet(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = AuthSheetTopRadius, topEnd = AuthSheetTopRadius))
            .background(AuthSheet)
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AuthHorizontalPadding)
            .padding(top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = AuthContentMaxWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
fun AuthScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        color = AuthTextPrimary,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        lineHeight = 28.sp,
    )
}

@Composable
fun AuthScreenSubtitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier,
        color = AuthTextMuted,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center,
        lineHeight = 20.sp,
    )
}
