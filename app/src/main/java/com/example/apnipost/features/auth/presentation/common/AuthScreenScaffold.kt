package com.example.apnipost.features.auth.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.apnipost.core.theme.AuthGradientBottom
import com.example.apnipost.core.theme.AuthGradientTop
import com.example.apnipost.core.theme.AuthSheet
import com.example.apnipost.core.theme.AuthTextMuted
import com.example.apnipost.core.theme.AuthTextPrimary

internal val AuthSheetTopRadius = 32.dp
internal val AuthHorizontalPadding = 24.dp
internal val AuthContentMaxWidth = 420.dp

/**
 * Shared auth chrome used by Login and OTP:
 * gradient hero + language chip + feature card + tagline + white bottom sheet.
 */
@Composable
fun AuthScreenScaffold(
    onLanguageClick: () -> Unit,
    modifier: Modifier = Modifier,
    bottomSheetContent: @Composable ColumnScope.() -> Unit,
) {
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
