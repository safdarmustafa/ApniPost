package com.example.apnipost.features.profile.presentation

import android.net.Uri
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
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.apnipost.BuildConfig
import com.example.apnipost.R
import com.example.apnipost.core.image.rememberProfilePhotoModel
import com.example.apnipost.core.theme.ApniPostTheme

private val ProfileCardRadius = 20.dp
private val ProfileAccentBlue = Color(0xFF4A7DFF)
private val ProfileAccentBlueSoft = Color(0xFF4A7DFF).copy(alpha = 0.12f)

/**
 * Stateless Profile screen (UI only).
 * Session fields are passed in from the caller (SessionManager).
 */
@Composable
fun ProfileScreen(
    name: String,
    phone: String,
    profilePhotoUri: Uri? = null,
    modifier: Modifier = Modifier,
    onEditProfileClick: () -> Unit = {},
    onShareAppClick: () -> Unit = {},
    onAboutAppClick: () -> Unit = {},
    onPrivacyPolicyClick: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onRefundClick: () -> Unit = {},
    onSupportClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
) {
    val displayName = name.ifBlank { stringResource(R.string.auth_your_name) }
    val photoModel: Any = rememberProfilePhotoModel(profilePhotoUri ?: R.drawable.profile_dummy)
    val displayPhone = remember(phone) { formatProfilePhone(phone) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 28.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 20.dp),
        )

        ProfileHeaderCard(
            name = displayName,
            phone = displayPhone,
            photoModel = photoModel,
        )

        Spacer(modifier = Modifier.height(28.dp))

        ProfileSection(title = stringResource(R.string.profile_section_account)) {
            ProfileMenuItem(
                icon = Icons.Outlined.Edit,
                label = stringResource(R.string.profile_edit_profile),
                onClick = onEditProfileClick,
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

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = stringResource(
                R.string.profile_version_format,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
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
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ProfileCardRadius),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(128.dp)
                        .clip(CircleShape)
                        .background(ProfileAccentBlueSoft),
                )
                AsyncImage(
                    model = photoModel,
                    contentDescription = stringResource(R.string.profile_photo_content_description),
                    modifier = Modifier
                        .size(112.dp)
                        .clip(CircleShape)
                        .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            if (phone.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = phone,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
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
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = ProfileAccentBlue,
            letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing,
            modifier = Modifier.padding(start = 8.dp, bottom = 10.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(ProfileCardRadius),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 1.dp,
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
        MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
    } else {
        ProfileAccentBlueSoft
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = iconTint,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (destructive) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            },
        )
    }
}

@Composable
private fun ProfileMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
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

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileScreenPreview() {
    ApniPostTheme {
        ProfileScreen(
            name = "Saif Raza",
            phone = "9876543210",
            profilePhotoUri = null,
        )
    }
}
