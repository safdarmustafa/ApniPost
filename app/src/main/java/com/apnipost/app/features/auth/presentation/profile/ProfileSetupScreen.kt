package com.apnipost.app.features.auth.presentation.profile

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.apnipost.app.R
import com.apnipost.app.core.image.rememberImageSelectionLauncher
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.core.theme.AuthGradientBottom
import com.apnipost.app.core.theme.AuthGradientTop
import com.apnipost.app.core.theme.AuthLink
import com.apnipost.app.core.theme.AuthOtpBorder
import com.apnipost.app.core.theme.AuthSheet
import com.apnipost.app.core.theme.AuthTextMuted
import com.apnipost.app.core.theme.AuthTextPrimary

private val AvatarSize = 128.dp
private val ContentMaxWidth = 420.dp
private val ButtonHeight = 52.dp
private val ButtonCornerRadius = 14.dp
private val ColorError = Color(0xFFD32F2F)

/**
 * Stateless Profile Setup UI.
 * Choose Photo uses the shared gallery → crop → optimize pipeline (same as Edit Profile).
 */
@Composable
fun ProfileSetupScreen(
    name: String,
    photoUri: Uri?,
    isContinueEnabled: Boolean,
    showNameError: Boolean,
    onNameChange: (String) -> Unit,
    onPhotoSelected: (Uri?) -> Unit,
    onContinueClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    errorMessage: String? = null,
) {
    val imagePickerCrop = rememberImageSelectionLauncher(
        onImageReady = { readyUri -> onPhotoSelected(readyUri) },
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AuthSheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp)
                .widthIn(max = ContentMaxWidth)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(40.dp))

            Text(
                text = stringResource(R.string.profile_setup_title),
                color = AuthTextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.profile_setup_subtitle),
                color = AuthTextMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(36.dp))

            ProfileAvatar(
                photoUri = photoUri,
                modifier = Modifier.size(AvatarSize),
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(
                onClick = {
                    if (!isLoading) imagePickerCrop.launchGallery()
                },
                enabled = !isLoading,
                shape = RoundedCornerShape(ButtonCornerRadius),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = AuthLink,
                ),
                border = BorderStroke(1.5.dp, AuthOtpBorder),
            ) {
                Text(
                    text = stringResource(R.string.profile_setup_choose_photo),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading,
                label = { Text(stringResource(R.string.profile_setup_name_label)) },
                singleLine = true,
                isError = showNameError,
                supportingText = if (showNameError) {
                    {
                        Text(stringResource(R.string.profile_setup_name_error))
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AuthLink,
                    unfocusedBorderColor = AuthOtpBorder,
                    focusedLabelColor = AuthLink,
                    cursorColor = AuthLink,
                    errorBorderColor = ColorError,
                    errorLabelColor = ColorError,
                    errorSupportingTextColor = ColorError,
                    focusedTextColor = AuthTextPrimary,
                    unfocusedTextColor = AuthTextPrimary,
                ),
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = errorMessage,
                    color = ColorError,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = onContinueClick,
                enabled = isContinueEnabled && !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ButtonHeight),
                shape = RoundedCornerShape(ButtonCornerRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AuthGradientBottom,
                    contentColor = Color.White,
                    disabledContainerColor = AuthGradientBottom.copy(alpha = 0.4f),
                    disabledContentColor = Color.White.copy(alpha = 0.8f),
                ),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.profile_setup_continue),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun ProfileAvatar(
    photoUri: Uri?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        AuthGradientTop.copy(alpha = 0.18f),
                        AuthGradientBottom.copy(alpha = 0.22f),
                    ),
                ),
            )
            .border(2.dp, AuthOtpBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (photoUri != null) {
            AsyncImage(
                model = photoUri,
                contentDescription = stringResource(R.string.profile_setup_photo_content_description),
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = stringResource(R.string.profile_setup_photo_content_description),
                modifier = Modifier.size(56.dp),
                tint = AuthLink.copy(alpha = 0.85f),
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileSetupScreenPreview() {
    ApniPostTheme {
        ProfileSetupScreen(
            name = "Saif",
            photoUri = null,
            isContinueEnabled = true,
            showNameError = false,
            onNameChange = {},
            onPhotoSelected = {},
            onContinueClick = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ProfileSetupScreenEmptyPreview() {
    ApniPostTheme {
        ProfileSetupScreen(
            name = "",
            photoUri = null,
            isContinueEnabled = false,
            showNameError = true,
            onNameChange = {},
            onPhotoSelected = {},
            onContinueClick = {},
        )
    }
}
