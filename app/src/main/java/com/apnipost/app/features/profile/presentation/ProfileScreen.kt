package com.apnipost.app.features.profile.presentation

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.apnipost.app.BuildConfig
import com.apnipost.app.R
import com.apnipost.app.core.image.rememberProfilePhotoModel
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.ui.language.LanguagePickerSheet

private val ProfileCardRadius = 16.dp
private val ProfileAccentBlue = Color(0xFF4A7DFF)
private val ProfileAccentBlueSoft = Color(0xFF4A7DFF).copy(alpha = 0.10f)
private val PremiumPrimary = Color(0xFF0B1F4D)
private val PremiumAccent = Color(0xFF2F80ED)
private val ProfileHeaderPhotoSize = 104.dp
private val ProfileMenuIconSize = 36.dp

/**
 * Profile screen with independent sections:
 * Header (session) · Membership (backend) · Settings (static).
 */
@Composable
fun ProfileScreen(
    name: String,
    phone: String,
    profilePhotoUri: Uri? = null,
    membershipUiState: MembershipUiState = MembershipUiState.Loading,
    isCancellingAutoRenewal: Boolean = false,
    cancelToastMessageRes: Int? = null,
    cancelToastNonce: Long = 0L,
    modifier: Modifier = Modifier,
    onEditProfileClick: () -> Unit = {},
    onGoPremiumClick: () -> Unit = {},
    onCancelAutoRenewalClick: () -> Unit = {},
    onShareAppClick: () -> Unit = {},
    onAboutAppClick: () -> Unit = {},
    onPrivacyPolicyClick: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onRefundClick: () -> Unit = {},
    onSupportClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    var showLanguageSheet by remember { mutableStateOf(false) }
    // Ignore toasts already present when Profile opens (shared SubscriptionViewModel).
    val initialCancelToastNonce = remember { cancelToastNonce }

    LaunchedEffect(cancelToastNonce) {
        if (cancelToastNonce == 0L || cancelToastNonce == initialCancelToastNonce) {
            return@LaunchedEffect
        }
        val resId = cancelToastMessageRes ?: return@LaunchedEffect
        Toast.makeText(context, context.getString(resId), Toast.LENGTH_SHORT).show()
    }

    if (showLanguageSheet) {
        LanguagePickerSheet(onDismiss = { showLanguageSheet = false })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp)
            .padding(top = 16.dp, bottom = 36.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 8.dp),
        )

        ProfileHeaderSection(
            name = name,
            phone = phone,
            profilePhotoUri = profilePhotoUri,
        )

        // Temporarily hide Membership UI (composables retained; backend state still loads).
        // ProfileMembershipSection(
        //     state = membershipUiState,
        //     isCancellingAutoRenewal = isCancellingAutoRenewal,
        //     onGoPremiumClick = onGoPremiumClick,
        //     onCancelAutoRenewalClick = onCancelAutoRenewalClick,
        // )

        Spacer(modifier = Modifier.height(32.dp))

        ProfileSettingsSection(
            onEditProfileClick = onEditProfileClick,
            onLanguageClick = { showLanguageSheet = true },
            onShareAppClick = onShareAppClick,
            onAboutAppClick = onAboutAppClick,
            onPrivacyPolicyClick = onPrivacyPolicyClick,
            onTermsClick = onTermsClick,
            onRefundClick = onRefundClick,
            onSupportClick = onSupportClick,
            onLogoutClick = onLogoutClick,
            onDeleteAccountClick = onDeleteAccountClick,
        )
    }
}

/**
 * Session-backed identity. Params are independent of [MembershipUiState]
 * so membership refresh does not invalidate this section's inputs.
 */
@Composable
private fun ProfileHeaderSection(
    name: String,
    phone: String,
    profilePhotoUri: Uri?,
) {
    val displayName = name.ifBlank { stringResource(R.string.auth_your_name) }
    val photoModel: Any = rememberProfilePhotoModel(profilePhotoUri ?: R.drawable.profile_dummy)
    val displayPhone = remember(phone) { formatProfilePhone(phone) }

    ProfileHeaderCard(
        name = displayName,
        phone = displayPhone,
        photoModel = photoModel,
    )
}

/**
 * Membership block — Loading skeleton until subscription-status resolves.
 */
@Composable
private fun ProfileMembershipSection(
    state: MembershipUiState,
    isCancellingAutoRenewal: Boolean,
    onGoPremiumClick: () -> Unit,
    onCancelAutoRenewalClick: () -> Unit,
) {
    var showCancelDialog by remember { mutableStateOf(false) }
    var cancelRequestStarted by remember { mutableStateOf(false) }

    // Close dialog after cancel-subscription finishes (success or failure).
    LaunchedEffect(isCancellingAutoRenewal) {
        if (isCancellingAutoRenewal) {
            cancelRequestStarted = true
        } else if (cancelRequestStarted) {
            showCancelDialog = false
            cancelRequestStarted = false
        }
    }

    when (state) {
        MembershipUiState.Loading -> {
            MembershipSkeleton()
        }
        is MembershipUiState.Premium -> {
            // Active renewing vs cancelled-but-still-Premium (inferred from existing autopay flag).
            val isAutoRenewing = state.autopayEnabled
            PremiumMembershipBadge(
                endDate = state.endDate,
                isAutoRenewing = isAutoRenewing,
            )
            Spacer(modifier = Modifier.height(12.dp))
            MembershipStatusMessage(isAutoRenewing = isAutoRenewing)
            Spacer(modifier = Modifier.height(12.dp))
            MembershipDetailsCard(
                planType = state.planType,
                endDate = state.endDate,
                nextBillingDate = state.nextBillingDate,
                autopayEnabled = state.autopayEnabled,
                isAutoRenewing = isAutoRenewing,
            )
            Spacer(modifier = Modifier.height(16.dp))
            CancelAutoRenewalSection(
                enabled = !isCancellingAutoRenewal,
                isLoading = isCancellingAutoRenewal,
                onClick = { showCancelDialog = true },
            )
        }
        MembershipUiState.NonPremium -> {
            PremiumBannerCard(
                isPremium = false,
                onClick = onGoPremiumClick,
            )
        }
    }

    if (showCancelDialog) {
        CancelAutoRenewalConfirmDialog(
            isLoading = isCancellingAutoRenewal,
            onKeepSubscription = {
                if (!isCancellingAutoRenewal) {
                    showCancelDialog = false
                }
            },
            onCancelRenewal = onCancelAutoRenewalClick,
            onDismissRequest = {
                if (!isCancellingAutoRenewal) {
                    showCancelDialog = false
                }
            },
        )
    }
}

@Composable
private fun CancelAutoRenewalConfirmDialog(
    isLoading: Boolean,
    onKeepSubscription: () -> Unit,
    onCancelRenewal: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = stringResource(R.string.profile_cancel_auto_renewal_dialog_title))
        },
        text = {
            Text(text = stringResource(R.string.profile_cancel_auto_renewal_dialog_message))
        },
        confirmButton = {
            TextButton(
                onClick = onCancelRenewal,
                enabled = !isLoading,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(text = stringResource(R.string.profile_cancel_auto_renewal_confirm))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepSubscription,
                enabled = !isLoading,
            ) {
                Text(text = stringResource(R.string.profile_cancel_auto_renewal_keep))
            }
        },
    )
}

@Composable
private fun MembershipSkeleton(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "membershipSkeleton")
    val alpha by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    val shimmer = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f * alpha)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(shimmer),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .clip(RoundedCornerShape(ProfileCardRadius))
                .background(shimmer),
        )
    }
}

/**
 * Static account / legal / actions menus. Independent of membership state.
 */
@Composable
private fun ProfileSettingsSection(
    onEditProfileClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onShareAppClick: () -> Unit,
    onAboutAppClick: () -> Unit,
    onPrivacyPolicyClick: () -> Unit,
    onTermsClick: () -> Unit,
    onRefundClick: () -> Unit,
    onSupportClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
) {
    ProfileSection(title = stringResource(R.string.profile_section_account)) {
        ProfileMenuItem(
            icon = Icons.Outlined.Edit,
            label = stringResource(R.string.profile_edit_profile),
            onClick = onEditProfileClick,
        )
        ProfileMenuDivider()
        ProfileMenuItem(
            icon = Icons.Outlined.Language,
            label = stringResource(R.string.language_title),
            onClick = onLanguageClick,
        )
        ProfileMenuDivider()
        ProfileMenuItem(
            icon = Icons.Outlined.Share,
            label = stringResource(R.string.profile_share_app),
            onClick = onShareAppClick,
        )
        ProfileMenuDivider()
        ProfileMenuItem(
            icon = Icons.Outlined.Info,
            label = stringResource(R.string.profile_about_app),
            onClick = onAboutAppClick,
        )
    }

    Spacer(modifier = Modifier.height(22.dp))

    ProfileSection(title = stringResource(R.string.profile_section_legal_support)) {
        ProfileMenuItem(
            icon = Icons.Outlined.Lock,
            label = stringResource(R.string.profile_privacy_policy),
            onClick = onPrivacyPolicyClick,
        )
        ProfileMenuDivider()
        ProfileMenuItem(
            icon = Icons.AutoMirrored.Outlined.List,
            label = stringResource(R.string.profile_terms_conditions),
            onClick = onTermsClick,
        )
        ProfileMenuDivider()
        ProfileMenuItem(
            icon = Icons.Outlined.Warning,
            label = stringResource(R.string.profile_refund_cancellation),
            onClick = onRefundClick,
        )
        ProfileMenuDivider()
        ProfileMenuItem(
            icon = Icons.Outlined.Email,
            label = stringResource(R.string.profile_support),
            onClick = onSupportClick,
        )
    }

    Spacer(modifier = Modifier.height(22.dp))

    ProfileSection(title = stringResource(R.string.profile_section_account_actions)) {
        ProfileMenuItem(
            icon = Icons.AutoMirrored.Outlined.ExitToApp,
            label = stringResource(R.string.profile_logout),
            onClick = onLogoutClick,
        )
        ProfileMenuDivider()
        ProfileMenuItem(
            icon = Icons.Outlined.Delete,
            label = stringResource(R.string.profile_delete_account),
            onClick = onDeleteAccountClick,
            destructive = true,
        )
    }

    Spacer(modifier = Modifier.height(28.dp))

    Text(
        text = stringResource(
            R.string.profile_version_format,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
        ),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PremiumBannerCard(
    isPremium: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ProfileCardRadius))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(ProfileCardRadius),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(PremiumPrimary, PremiumAccent),
                    ),
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.WorkspacePremium,
                    contentDescription = null,
                    tint = Color.White,
                )
            }
            Spacer(modifier = Modifier.size(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPremium) {
                        stringResource(R.string.profile_premium_active)
                    } else {
                        stringResource(R.string.profile_go_premium)
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isPremium) {
                        stringResource(R.string.subscription_already_premium)
                    } else {
                        stringResource(R.string.profile_membership_message_expired_body)
                    },
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun PremiumMembershipBadge(
    endDate: String?,
    isAutoRenewing: Boolean,
    modifier: Modifier = Modifier,
) {
    val validTill = formatMembershipDate(endDate)
        ?: stringResource(R.string.profile_membership_value_placeholder)
    val statusChip = if (isAutoRenewing) {
        stringResource(R.string.profile_premium_active_chip)
    } else {
        stringResource(R.string.profile_premium_cancelled_chip)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            PremiumPrimary,
                            Color(0xFF163A7A),
                            PremiumAccent,
                        ),
                    ),
                )
                .padding(horizontal = 20.dp, vertical = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WorkspacePremium,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(modifier = Modifier.size(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.profile_premium_member),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.18f),
                    ) {
                        Text(
                            text = statusChip,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.profile_premium_valid_till),
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = validTill,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun MembershipStatusMessage(
    isAutoRenewing: Boolean,
    modifier: Modifier = Modifier,
) {
    val title = if (isAutoRenewing) {
        stringResource(R.string.profile_membership_message_active_title)
    } else {
        stringResource(R.string.profile_membership_message_cancelled_title)
    }
    val body = if (isAutoRenewing) {
        stringResource(R.string.profile_membership_message_active_body)
    } else {
        stringResource(R.string.profile_membership_message_cancelled_body)
    }
    val accent = if (isAutoRenewing) {
        Color(0xFF1F9D63)
    } else {
        MaterialTheme.colorScheme.error
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ProfileCardRadius),
        color = accent.copy(alpha = 0.08f),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
            )
        }
    }
}

@Composable
private fun MembershipDetailsCard(
    planType: String?,
    endDate: String?,
    nextBillingDate: String?,
    autopayEnabled: Boolean,
    isAutoRenewing: Boolean,
    modifier: Modifier = Modifier,
) {
    val planLabel = when (planType?.lowercase()) {
        "trial" -> stringResource(R.string.profile_membership_plan_trial)
        else -> stringResource(R.string.profile_membership_plan_monthly)
    }
    val statusLabel = if (isAutoRenewing) {
        stringResource(R.string.profile_membership_status_active)
    } else {
        stringResource(R.string.profile_membership_status_cancelled)
    }
    val validUntil = formatMembershipDate(endDate)
        ?: stringResource(R.string.profile_membership_value_placeholder)
    val nextBilling = formatMembershipDate(nextBillingDate)
    val autopayLabel = if (autopayEnabled) {
        stringResource(R.string.profile_membership_on)
    } else {
        stringResource(R.string.profile_membership_off)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ProfileCardRadius),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_membership_details_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(16.dp))
            MembershipDetailRow(
                label = stringResource(R.string.profile_membership_plan),
                value = planLabel,
            )
            Spacer(modifier = Modifier.height(14.dp))
            MembershipDetailRow(
                label = stringResource(R.string.profile_membership_status),
                value = statusLabel,
            )
            Spacer(modifier = Modifier.height(14.dp))
            MembershipDetailRow(
                label = stringResource(R.string.profile_membership_auto_renewal),
                value = autopayLabel,
            )
            Spacer(modifier = Modifier.height(14.dp))
            MembershipDetailRow(
                label = stringResource(R.string.profile_premium_valid_till),
                value = validUntil,
            )
            if (nextBilling != null) {
                Spacer(modifier = Modifier.height(14.dp))
                MembershipDetailRow(
                    label = stringResource(R.string.profile_membership_next_billing),
                    value = nextBilling,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            MembershipDetailRow(
                label = stringResource(R.string.profile_membership_price),
                value = stringResource(R.string.profile_membership_price_value),
            )
        }
    }
}

@Composable
private fun MembershipDetailRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
        )
    }
}

@Composable
private fun CancelAutoRenewalSection(
    onClick: () -> Unit,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ProfileCardRadius))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(ProfileCardRadius),
                )
                .alpha(if (enabled) 1f else 0.55f)
                .clickable(enabled = enabled, onClick = onClick),
            shape = RoundedCornerShape(ProfileCardRadius),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 0.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.profile_cancel_auto_renewal),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.profile_cancel_auto_renewal_helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = MaterialTheme.typography.bodySmall.lineHeight,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ProfileHeaderCard(
    name: String,
    phone: String,
    photoModel: Any,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = photoModel,
            contentDescription = stringResource(R.string.profile_photo_content_description),
            modifier = Modifier
                .size(ProfileHeaderPhotoSize)
                .clip(CircleShape)
                .border(2.dp, ProfileAccentBlueSoft, CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop,
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        )

        if (phone.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = phone,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun ProfileSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(ProfileCardRadius),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun ProfileMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val contentColor = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val iconTint = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        ProfileAccentBlue
    }
    val iconBackground = if (destructive) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
    } else {
        ProfileAccentBlueSoft
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(ProfileMenuIconSize)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = iconTint,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (destructive) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            },
        )
    }
}

@Composable
private fun ProfileMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}

private fun formatProfilePhone(phone: String): String {
    val digits = phone.filter { it.isDigit() }
    return when {
        digits.length == 10 -> "+91 $digits"
        phone.isBlank() -> ""
        else -> phone
    }
}

/** Formats ISO / date strings from subscription-status for display. */
private fun formatMembershipDate(raw: String?): String? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return value.take(10)
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileScreenPreview() {
    ApniPostTheme {
        ProfileScreen(
            name = "Saif Raza",
            phone = "9876543210",
            profilePhotoUri = null,
            membershipUiState = MembershipUiState.Premium(
                endDate = "2026-09-01",
                nextBillingDate = "2026-09-01",
                autopayEnabled = true,
                planType = "monthly",
            ),
        )
    }
}
