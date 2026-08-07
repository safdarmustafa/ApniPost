package com.apnipost.app.features.auth.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
 * Placeholder for the festive template preview card from the design.
 */
@Composable
private fun AuthFeatureCard(
    side: Dp,
    modifier: Modifier = Modifier,
) {
    val scale = (side / AuthFeatureCardMaxSide).coerceIn(0.55f, 1f)
    val photoCircle = 100.dp * scale
    val photoIcon = 28.dp * scale
    val nameGap = 12.dp * scale

    Box(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = Color.White.copy(alpha = 0.45f),
                spotColor = Color.White.copy(alpha = 0.45f),
            )
            .size(side)
            .clip(RoundedCornerShape(20.dp))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFF8A65),
                        Color(0xFFFFCC80),
                        Color(0xFF81D4FA),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(photoCircle)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = Color(0xFF90A4AE),
                        modifier = Modifier.size(photoIcon),
                    )
                    Text(
                        text = stringResource(R.string.auth_your_photo),
                        color = Color(0xFF78909C),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(nameGap))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.auth_your_name),
                    color = Color(0xFF90A4AE),
                    fontSize = 12.sp,
                )
            }
        }
    }
}
