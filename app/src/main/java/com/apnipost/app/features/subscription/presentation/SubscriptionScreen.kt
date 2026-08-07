package com.apnipost.app.features.subscription.presentation

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apnipost.app.R
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.features.subscription.checkout.SubscriptionPaymentDebug
import kotlinx.coroutines.delay

private val PremiumPrimary = Color(0xFF0B1F4D)
private val PremiumAccent = Color(0xFF2F80ED)
private val PremiumCard = Color(0xFFF8FAFF)
private val PremiumBackground = Color(0xFFFFFFFF)
private val PremiumMuted = Color(0xFF5B6B8C)
private val PremiumSuccess = Color(0xFF1F9D63)

/**
 * World-class Premium subscription screen.
 * Stateless UI — checkout / status live in [SubscriptionViewModel].
 */
@Composable
fun SubscriptionScreen(
    uiState: SubscriptionUiState,
    onBackClick: () -> Unit,
    onContinueClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onStatusCheckClick: () -> Unit = {},
    onRetryPaymentClick: () -> Unit = {},
    onNotNowClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(40)
        visible = true
    }

    val context = LocalContext.current
    LaunchedEffect(uiState.toastNonce) {
        if (uiState.toastNonce == 0L) return@LaunchedEffect
        val message = uiState.toastMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PremiumBackground),
    ) {
        // Soft ambient gradient wash
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFE8F0FF),
                            PremiumBackground,
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.subscription_back),
                        tint = PremiumPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.subscription_toolbar),
                    color = PremiumPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 12.dp),
            ) {
                AnimatedVisibility(
                    visible = visible,
                    enter = fadeIn(tween(450)) + slideInVertically(
                        initialOffsetY = { it / 8 },
                        animationSpec = tween(500, easing = FastOutSlowInEasing),
                    ),
                ) {
                    HeroSection(isPremium = uiState.isPremium)
                }

                Spacer(modifier = Modifier.height(22.dp))

                AnimatedVisibility(
                    visible = visible,
                    enter = fadeIn(tween(500, delayMillis = 80)) +
                        scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                ) {
                    MonthlyPlanCard()
                }

                Spacer(modifier = Modifier.height(26.dp))

                AnimatedVisibility(
                    visible = visible,
                    enter = fadeIn(tween(550, delayMillis = 140)) +
                        slideInVertically(initialOffsetY = { it / 10 }),
                ) {
                    BenefitsSection()
                }

                Spacer(modifier = Modifier.height(26.dp))

                AnimatedVisibility(
                    visible = visible,
                    enter = fadeIn(tween(600, delayMillis = 200)),
                ) {
                    TrustSection()
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Cancel UI is a full-screen modal overlay — not an in-scroll banner.
                if (!uiState.showPaymentCancelled) {
                    uiState.errorMessage?.let { message ->
                        StatusBanner(message = message, isError = true)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    uiState.infoMessage?.let { message ->
                        StatusBanner(message = message, isError = false)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                Spacer(modifier = Modifier.height(100.dp))
            }
        }

        val showCancelModal = uiState.showPaymentCancelled && !uiState.isPremium
        val isBusy = uiState.isLoading || uiState.isVerifying || uiState.isCheckoutInProgress

        // TEMP debug: log whenever Continue busy state changes.
        LaunchedEffect(
            isBusy,
            uiState.isLoading,
            uiState.isVerifying,
            uiState.isCheckoutInProgress,
        ) {
            SubscriptionPaymentDebug.log(
                "UI isBusy=$isBusy " +
                    "(isLoading=${uiState.isLoading} isVerifying=${uiState.isVerifying} " +
                    "isCheckoutInProgress=${uiState.isCheckoutInProgress} " +
                    "showCancelModal=$showCancelModal)",
            )
        }

        if (showCancelModal) {
            PaymentCancelledModal(
                isRetryBusy = isBusy,
                onRetryPaymentClick = onRetryPaymentClick,
                onNotNowClick = onNotNowClick,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            StickyCtaBar(
                isPremium = uiState.isPremium,
                isBusy = isBusy,
                onContinueClick = onContinueClick,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun HeroSection(isPremium: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PremiumBadgePulse()
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.subscription_title),
            color = PremiumPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            letterSpacing = (-0.4).sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isPremium) {
                stringResource(R.string.subscription_already_premium)
            } else {
                stringResource(R.string.subscription_subtitle)
            },
            color = PremiumMuted,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@Composable
private fun PremiumBadgePulse() {
    val infinite = rememberInfiniteTransition(label = "badgePulse")
    val scale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "badgeScale",
    )
    Box(
        modifier = Modifier
            .scale(scale)
            .shadow(12.dp, CircleShape, ambientColor = PremiumAccent.copy(alpha = 0.35f))
            .size(72.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(PremiumPrimary, PremiumAccent),
                    start = Offset(0f, 0f),
                    end = Offset(120f, 140f),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.WorkspacePremium,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable
private fun MonthlyPlanCard() {
    val infinite = rememberInfiniteTransition(label = "cardFloat")
    val lift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cardLift",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = lift.dp)
            .shadow(
                elevation = 18.dp,
                shape = RoundedCornerShape(28.dp),
                ambientColor = PremiumPrimary.copy(alpha = 0.12f),
                spotColor = PremiumAccent.copy(alpha = 0.18f),
            ),
        shape = RoundedCornerShape(28.dp),
        color = PremiumCard,
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFF8FAFF),
                            Color(0xFFEEF4FF),
                            Color(0xFFE4EDFF),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.9f),
                            PremiumAccent.copy(alpha = 0.25f),
                        ),
                    ),
                    shape = RoundedCornerShape(28.dp),
                )
                .padding(22.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.subscription_plan_label),
                        color = PremiumAccent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = PremiumAccent.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = stringResource(R.string.subscription_best_value),
                            color = PremiumAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = stringResource(R.string.subscription_price),
                        color = PremiumPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 40.sp,
                        letterSpacing = (-1).sp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.subscription_price_period),
                        color = PremiumMuted,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.subscription_plan_recurring_note),
                    color = PremiumMuted,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(14.dp))
                PlanChipRow()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanChipRow() {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlanChip(text = stringResource(R.string.subscription_cancel_anytime))
        PlanChip(text = stringResource(R.string.subscription_auto_renewal))
    }
}

@Composable
private fun PlanChip(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.85f),
    ) {
        Text(
            text = text,
            color = PremiumPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun BenefitsSection() {
    Column {
        Text(
            text = stringResource(R.string.subscription_benefits_title),
            color = PremiumPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
        Spacer(modifier = Modifier.height(14.dp))
        BenefitCheckRow(text = stringResource(R.string.subscription_benefit_unlimited_title))
        Spacer(modifier = Modifier.height(10.dp))
        BenefitCheckRow(text = stringResource(R.string.subscription_benefit_templates_title))
        Spacer(modifier = Modifier.height(10.dp))
        BenefitCheckRow(text = stringResource(R.string.subscription_benefit_priority_title))
        Spacer(modifier = Modifier.height(10.dp))
        BenefitCheckRow(text = stringResource(R.string.subscription_benefit_performance_title))
    }
}

@Composable
private fun BenefitCheckRow(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = PremiumCard,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = PremiumSuccess,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                color = PremiumPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TrustSection() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(PremiumCard)
            .padding(18.dp),
    ) {
        Text(
            text = stringResource(R.string.subscription_trust_title),
            color = PremiumPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
        )
        Spacer(modifier = Modifier.height(12.dp))
        TrustRow(
            icon = Icons.Outlined.Lock,
            text = stringResource(R.string.subscription_trust_cashfree),
        )
    }
}

@Composable
private fun TrustRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PremiumSuccess,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            color = PremiumMuted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatusBanner(message: String, isError: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isError) Color(0xFFFFF1F1) else Color(0xFFEEF8F2),
    ) {
        Text(
            text = message,
            color = if (isError) Color(0xFFB42318) else PremiumSuccess,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun PaymentCancelledModal(
    isRetryBusy: Boolean,
    onRetryPaymentClick: () -> Unit,
    onNotNowClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 24.dp)
            .navigationBarsPadding()
            .statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.subscription_payment_cancel_title),
                    color = PremiumPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.subscription_payment_cancel_body),
                    color = PremiumMuted,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(PremiumPrimary, PremiumAccent),
                            ),
                        )
                        .pointerInput(isRetryBusy) {
                            detectTapGestures(
                                onPress = {
                                    if (isRetryBusy) return@detectTapGestures
                                    tryAwaitRelease()
                                    onRetryPaymentClick()
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isRetryBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.subscription_retry_payment),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, PremiumPrimary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .pointerInput(isRetryBusy) {
                            detectTapGestures(
                                onPress = {
                                    if (isRetryBusy) return@detectTapGestures
                                    tryAwaitRelease()
                                    onNotNowClick()
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.subscription_not_now),
                        color = PremiumPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun StickyCtaBar(
    isPremium: Boolean,
    isBusy: Boolean,
    onContinueClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "ctaScale",
    )

    val shimmer = rememberInfiniteTransition(label = "ctaShimmer")
    val shimmerX by shimmer.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerX",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White.copy(alpha = 0.96f),
        shadowElevation = 16.dp,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) {
            if (isPremium) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(PremiumSuccess.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.subscription_cta_active),
                        color = PremiumSuccess,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(scale)
                        .height(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(PremiumPrimary, PremiumAccent, Color(0xFF56A0FF)),
                                start = Offset(shimmerX - 400f, 0f),
                                end = Offset(shimmerX, 180f),
                            ),
                        )
                        .pointerInput(isBusy) {
                            detectTapGestures(
                                onPress = {
                                    if (isBusy) return@detectTapGestures
                                    pressed = true
                                    tryAwaitRelease()
                                    pressed = false
                                    onContinueClick()
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.subscription_cta),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.subscription_cta_note),
                    color = PremiumMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SubscriptionScreenPreview() {
    ApniPostTheme {
        SubscriptionScreen(
            uiState = SubscriptionUiState(),
            onBackClick = {},
            onContinueClick = {},
        )
    }
}
