package com.apnipost.app.features.subscription.presentation

import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apnipost.app.R
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.features.subscription.checkout.CashfreeSubscriptionCheckout
import com.apnipost.app.features.subscription.checkout.InstalledUpiApp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Reference design palette (subscription screen only).
private val ScreenBg = Color(0xFFF5F7FB)
private val TextPrimary = Color(0xFF1A1F36)
private val TextSecondary = Color(0xFF6B7280)
private val BrandBlue = Color(0xFF1A73E8)
private val BrandBlueDark = Color(0xFF0D5BD7)
private val BrandBlueLight = Color(0xFF4B9BFF)
private val IconCircleBg = Color(0xFFE8F1FF)
private val CardWhite = Color(0xFFFFFFFF)
private val DividerColor = Color(0xFFEEF1F6)
private val PillBg = Color(0xFFE8F1FF)
private val SuccessGreen = Color(0xFF1F9D63)
private val CardShape = RoundedCornerShape(18.dp)
private val CtaShape = RoundedCornerShape(16.dp)

/**
 * Premium subscription screen — UI matched to product reference.
 * Stateless: checkout / status live in [SubscriptionViewModel].
 * Public API unchanged so navigation and payment keep working.
 */
@Composable
fun SubscriptionScreen(
    uiState: SubscriptionUiState,
    onBackClick: () -> Unit,
    onContinueClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onStatusCheckClick: () -> Unit = {},
    onRetryPaymentClick: () -> Unit = {},
    onNotNowClick: () -> Unit = {},
    onUpiAppSelected: (packageName: String) -> Unit = {},
    onUpiPickerDismissed: () -> Unit = {},
    onNoUpiAppsAvailable: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(uiState.toastNonce, uiState.toastMessageRes) {
        if (uiState.toastNonce == 0L) return@LaunchedEffect
        val resId = uiState.toastMessageRes ?: return@LaunchedEffect
        Toast.makeText(context, context.getString(resId), Toast.LENGTH_SHORT).show()
    }

    val showCancelModal = uiState.showPaymentCancelled && !uiState.isPremium
    val isBusy = uiState.isLoading ||
        uiState.isVerifying ||
        uiState.isCheckoutInProgress ||
        uiState.showUpiAppPicker

    LaunchedEffect(
        isBusy,
        uiState.isLoading,
        uiState.isVerifying,
        uiState.isCheckoutInProgress,
        uiState.showUpiAppPicker,
    ) {
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ScreenBg),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            TopBar(onBackClick = onBackClick)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HeroSection(isPremium = uiState.isPremium)

                Spacer(modifier = Modifier.height(22.dp))

                PricingCard()

                Spacer(modifier = Modifier.height(16.dp))

                FeaturesCard()

                Spacer(modifier = Modifier.height(16.dp))

                TrustRow()

                if (!uiState.showPaymentCancelled) {
                    uiState.errorMessageRes?.let { resId ->
                        Spacer(modifier = Modifier.height(12.dp))
                        StatusBanner(message = stringResource(resId), isError = true)
                    }
                    uiState.infoMessageRes?.let { resId ->
                        Spacer(modifier = Modifier.height(12.dp))
                        StatusBanner(message = stringResource(resId), isError = false)
                    }
                }

                // Space for sticky CTA bar
                Spacer(modifier = Modifier.height(140.dp))
            }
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

        if (uiState.showUpiAppPicker && !uiState.isPremium) {
            UpiAppPickerOverlay(
                onAppSelected = onUpiAppSelected,
                onDismiss = onUpiPickerDismissed,
                onNoUpiAppsAvailable = onNoUpiAppsAvailable,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TopBar(onBackClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBackClick) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.subscription_back),
                tint = TextPrimary,
            )
        }
        Text(
            text = stringResource(R.string.subscription_toolbar),
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
        )
    }
}

@Composable
private fun HeroSection(isPremium: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PremiumBadge()
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                    ),
                ) {
                    append("ApniPost ")
                }
                withStyle(
                    SpanStyle(
                        color = BrandBlue,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                    ),
                ) {
                    append(stringResource(R.string.subscription_hero_premium_word))
                }
            },
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isPremium) {
                stringResource(R.string.subscription_already_premium)
            } else {
                stringResource(R.string.subscription_hero_tagline)
            },
            color = TextSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun PremiumBadge() {
    val infinite = rememberInfiniteTransition(label = "premiumBadge")
    val pulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "badgePulse",
    )
    val glowAlpha by infinite.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.48f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowAlpha",
    )
    val sparkleAlpha by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sparkleAlpha",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(118.dp),
    ) {
        // Soft outer halo
        Box(
            modifier = Modifier
                .size(108.dp)
                .scale(pulse)
                .drawBehind {
                    val radius = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                BrandBlue.copy(alpha = glowAlpha),
                                BrandBlueLight.copy(alpha = glowAlpha * 0.45f),
                                Color.Transparent,
                            ),
                        ),
                        radius = radius,
                    )
                },
        )

        // Main badge disk
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .scale(pulse)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = BrandBlue.copy(alpha = 0.40f),
                    spotColor = BrandBlue.copy(alpha = 0.55f),
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF5BA8FF),
                            BrandBlue,
                            BrandBlueDark,
                        ),
                    ),
                ),
        ) {
            // Top gloss highlight
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .size(width = 48.dp, height = 22.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.38f),
                                Color.White.copy(alpha = 0.0f),
                            ),
                        ),
                    ),
            )
            // Soft rim
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.5.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.55f),
                                Color.White.copy(alpha = 0.08f),
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
            Icon(
                imageVector = Icons.Filled.WorkspacePremium,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(38.dp)
                    .shadow(
                        elevation = 4.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.15f),
                        spotColor = Color.Black.copy(alpha = 0.2f),
                    ),
            )
        }

        // Four-point sparkles around the badge
        Canvas(modifier = Modifier.fillMaxSize()) {
            val a = sparkleAlpha
            drawFourPointStar(
                center = Offset(size.width * 0.10f, size.height * 0.30f),
                outerRadius = 5.5.dp.toPx(),
                innerRadius = 2.2.dp.toPx(),
                color = Color(0xFF7BB8FF).copy(alpha = a),
            )
            drawFourPointStar(
                center = Offset(size.width * 0.90f, size.height * 0.24f),
                outerRadius = 4.2.dp.toPx(),
                innerRadius = 1.7.dp.toPx(),
                color = Color(0xFF8EC4FF).copy(alpha = a * 0.9f),
            )
            drawFourPointStar(
                center = Offset(size.width * 0.92f, size.height * 0.70f),
                outerRadius = 5.dp.toPx(),
                innerRadius = 2.dp.toPx(),
                color = Color(0xFF6BAEFF).copy(alpha = a),
            )
            drawFourPointStar(
                center = Offset(size.width * 0.14f, size.height * 0.76f),
                outerRadius = 3.4.dp.toPx(),
                innerRadius = 1.4.dp.toPx(),
                color = Color(0xFF9DCEFF).copy(alpha = a * 0.85f),
            )
            drawFourPointStar(
                center = Offset(size.width * 0.78f, size.height * 0.12f),
                outerRadius = 2.8.dp.toPx(),
                innerRadius = 1.1.dp.toPx(),
                color = Color(0xFFB6DCFF).copy(alpha = a * 0.75f),
            )
        }
    }
}

private fun DrawScope.drawFourPointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
) {
    val path = Path()
    val points = 4
    for (i in 0 until points * 2) {
        val radius = if (i % 2 == 0) outerRadius else innerRadius
        val angle = (i * PI / points) - PI / 2
        val x = center.x + (radius * cos(angle)).toFloat()
        val y = center.y + (radius * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    // Soft glow behind star
    drawCircle(
        color = color.copy(alpha = color.alpha * 0.35f),
        radius = outerRadius * 1.35f,
        center = center,
    )
    drawPath(path, color)
}

@Composable
private fun PricingCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = CardShape,
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.08f),
            ),
        shape = CardShape,
        color = CardWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = PillBg,
            ) {
                Text(
                    text = stringResource(R.string.subscription_price_today_only),
                    color = BrandBlue,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.subscription_price_amount),
                color = BrandBlue,
                fontWeight = FontWeight.Bold,
                fontSize = 44.sp,
                letterSpacing = (-0.5).sp,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.subscription_price_caption),
                color = TextSecondary,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
            )
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = DividerColor, thickness = 1.dp)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.subscription_billing_followup),
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FeaturesCard() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = CardShape,
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.08f),
            ),
        shape = CardShape,
        color = CardWhite,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            FeatureRow(
                icon = Icons.Outlined.Download,
                title = stringResource(R.string.subscription_feature_download_title),
                subtitle = stringResource(R.string.subscription_feature_download_body),
                showDivider = true,
            )
            FeatureRow(
                icon = Icons.Outlined.VerifiedUser,
                title = stringResource(R.string.subscription_feature_premium_title),
                subtitle = stringResource(R.string.subscription_feature_premium_body),
                showDivider = true,
            )
            FeatureRow(
                icon = null,
                title = stringResource(R.string.subscription_feature_adfree_title),
                subtitle = stringResource(R.string.subscription_feature_adfree_body),
                showDivider = true,
                useAdFreeIcon = true,
            )
            FeatureRow(
                icon = Icons.Outlined.HeadsetMic,
                title = stringResource(R.string.subscription_feature_support_title),
                subtitle = stringResource(R.string.subscription_feature_support_body),
                showDivider = false,
            )
        }
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector?,
    title: String,
    subtitle: String,
    showDivider: Boolean,
    useAdFreeIcon: Boolean = false,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(IconCircleBg),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    useAdFreeIcon -> AdFreeIcon()
                    icon != null -> Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = TextSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(22.dp),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                color = DividerColor,
                thickness = 1.dp,
            )
        }
    }
}

@Composable
private fun AdFreeIcon() {
    Box(
        modifier = Modifier.size(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "AD",
            color = BrandBlue,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 2.dp.toPx())
            drawLine(
                color = BrandBlue,
                start = Offset(size.width * 0.15f, size.height * 0.85f),
                end = Offset(size.width * 0.85f, size.height * 0.15f),
                strokeWidth = stroke.width,
            )
            // Outer ring
            drawCircle(
                color = BrandBlue,
                radius = size.minDimension / 2f - 1.dp.toPx(),
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }
    }
}

@Composable
private fun TrustRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.subscription_secure_payment),
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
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
            color = if (isError) Color(0xFFB42318) else SuccessGreen,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun UpiAppPickerOverlay(
    onAppSelected: (packageName: String) -> Unit,
    onDismiss: () -> Unit,
    onNoUpiAppsAvailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledUpiApp>?>(null) }
    var selectedPackage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        var active = true
        CashfreeSubscriptionCheckout.fetchInstalledUpiApps(context) { installed ->
            if (!active) return@fetchInstalledUpiApps
            if (installed.isEmpty()) {
                onNoUpiAppsAvailable()
            } else {
                apps = installed
            }
        }
        onDispose { active = false }
    }

    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.45f))
            .navigationBarsPadding()
            .statusBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = Color.White,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Text(
                    text = stringResource(R.string.subscription_upi_picker_title),
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.subscription_upi_picker_subtitle),
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(modifier = Modifier.height(16.dp))

                when (val list = apps) {
                    null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = BrandBlue,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            list.forEachIndexed { index, app ->
                                UpiAppRow(
                                    app = app,
                                    enabled = selectedPackage == null,
                                    onClick = {
                                        if (selectedPackage != null) return@UpiAppRow
                                        selectedPackage = app.packageName
                                        onAppSelected(app.packageName)
                                    },
                                )
                                if (index != list.lastIndex) {
                                    HorizontalDivider(color = DividerColor, thickness = 1.dp)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CtaShape)
                        .border(1.5.dp, BrandBlue.copy(alpha = 0.25f), CtaShape)
                        .clickable(enabled = selectedPackage == null) { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.subscription_upi_cancel),
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpiAppRow(
    app: InstalledUpiApp,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val iconBitmap = remember(app.iconBase64) {
        runCatching {
            if (app.iconBase64.isBlank()) return@runCatching null
            val bytes = Base64.decode(app.iconBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(IconCircleBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = app.displayName.take(1).uppercase(),
                    color = BrandBlue,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = app.displayName,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(22.dp),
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
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.subscription_payment_cancel_body),
                    color = TextSecondary,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(CtaShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(BrandBlueLight, BrandBlue, BrandBlueDark),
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
                        .clip(CtaShape)
                        .border(1.5.dp, BrandBlue.copy(alpha = 0.25f), CtaShape)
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
                        color = TextPrimary,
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
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "ctaScale",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ScreenBg.copy(alpha = 0.98f),
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            if (isPremium) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(CtaShape)
                        .background(SuccessGreen.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.subscription_cta_active),
                        color = SuccessGreen,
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
                        .clip(CtaShape)
                        .shadow(
                            elevation = 10.dp,
                            shape = CtaShape,
                            ambientColor = BrandBlue.copy(alpha = 0.35f),
                            spotColor = BrandBlue.copy(alpha = 0.4f),
                        )
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    BrandBlueLight,
                                    BrandBlue,
                                    BrandBlueDark,
                                ),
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
                    // Soft highlight sheen on left
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path().apply {
                            moveTo(0f, size.height * 0.55f)
                            quadraticTo(
                                size.width * 0.25f,
                                size.height * 0.15f,
                                size.width * 0.55f,
                                size.height,
                            )
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(path, Color.White.copy(alpha = 0.18f))
                    }
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.subscription_cta_start),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(R.string.subscription_price_amount),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.subscription_cta_footer),
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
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
