package com.apnipost.app.features.auth.presentation.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apnipost.app.R

private val AuthFeatureCardMaxSide = 220.dp

@Composable
fun AuthHeroSection(
    onLanguageClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLanguageChip: Boolean = true,
) {
    Box(modifier = modifier.statusBarsPadding()) {
        if (showLanguageChip) {
            LanguageChip(
                onClick = onLanguageClick,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 8.dp),
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = AuthHorizontalPadding),
        ) {
            // Shrink only when the hero area is too short/narrow (keyboard / short phones).
            val cardSide = minOf(
                AuthFeatureCardMaxSide,
                maxWidth,
                maxHeight * 0.55f,
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.weight(0.35f))

                AuthFeatureCard(side = cardSide)

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.auth_tagline),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.weight(0.25f))
            }
        }
    }
}

/**
 * Festive template preview card (static art for Login / OTP hero).
 */
@Composable
private fun AuthFeatureCard(
    side: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = Color.White.copy(alpha = 0.45f),
                spotColor = Color.White.copy(alpha = 0.45f),
            )
            .size(side)
            .clip(RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(
                id = R.drawable.apnipost_logo_login_fit,
            ),
            contentDescription = stringResource(R.string.auth_preview_content_description),
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}
