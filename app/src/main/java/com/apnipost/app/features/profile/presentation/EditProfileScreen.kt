package com.apnipost.app.features.profile.presentation

import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.apnipost.app.R
import com.apnipost.app.core.image.rememberImageSelectionLauncher
import com.apnipost.app.core.image.rememberProfilePhotoModel
import com.apnipost.app.core.theme.ApniPostTheme

private val EditProfileCardRadius = 20.dp
private val EditProfileFieldRadius = 16.dp
private val EditProfileAccentBlue = Color(0xFF4A7DFF)
private val EditProfileAccentBlueSoft = Color(0xFF4A7DFF).copy(alpha = 0.12f)
private val AvatarSize = 120.dp
private val SaveButtonHeight = 56.dp

/**
 * Stateless Edit Profile UI.
 * Change Photo uses the shared gallery → crop pipeline; no upload in this phase.
 * Phone is never shown — it is supplied to the API from session only.
 */
@Composable
fun EditProfileScreen(
    name: String,
    photoUri: Uri?,
    isSaveEnabled: Boolean,
    showNameError: Boolean,
    isLoading: Boolean,
    onNameChange: (String) -> Unit,
    onPhotoSelected: (Uri?) -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
) {
    val photoModel: Any = rememberProfilePhotoModel(photoUri ?: R.drawable.profile_dummy)
    val imagePickerCrop = rememberImageSelectionLauncher(
        onImageReady = { readyUri -> onPhotoSelected(readyUri) },
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.edit_profile_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
        )

        Text(
            text = stringResource(R.string.edit_profile_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(EditProfileCardRadius),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            shadowElevation = 3.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(136.dp)
                            .clip(CircleShape)
                            .background(EditProfileAccentBlueSoft),
                    )
                    AsyncImage(
                        model = photoModel,
                        contentDescription = stringResource(
                            R.string.edit_profile_photo_content_description,
                        ),
                        modifier = Modifier
                            .size(AvatarSize)
                            .clip(CircleShape)
                            .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Crop,
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                OutlinedButton(
                    onClick = {
                        if (!isLoading) imagePickerCrop.launchGallery()
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(44.dp),
                ) {
                    Text(
                        text = stringResource(R.string.edit_profile_change_photo),
                        fontWeight = FontWeight.SemiBold,
                        color = EditProfileAccentBlue,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(EditProfileCardRadius),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp),
            ) {
                Text(
                    text = stringResource(R.string.edit_profile_name_label).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = EditProfileAccentBlue,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isLoading,
                    singleLine = true,
                    isError = showNameError,
                    supportingText = if (showNameError) {
                        {
                            Text(text = stringResource(R.string.edit_profile_name_error))
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(EditProfileFieldRadius),
                    colors = editProfileFieldColors(),
                )
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onSaveClick,
            enabled = isSaveEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(SaveButtonHeight),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = EditProfileAccentBlue,
                contentColor = Color.White,
                disabledContainerColor = EditProfileAccentBlue.copy(alpha = 0.4f),
                disabledContentColor = Color.White.copy(alpha = 0.85f),
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                )
            } else {
                Text(
                    text = stringResource(R.string.edit_profile_save),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun editProfileFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EditProfileAccentBlue,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
    errorBorderColor = MaterialTheme.colorScheme.error,
    focusedLabelColor = EditProfileAccentBlue,
)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun EditProfileScreenPreview() {
    ApniPostTheme {
        EditProfileScreen(
            name = "Saif Raza",
            photoUri = null,
            isSaveEnabled = true,
            showNameError = false,
            isLoading = false,
            onNameChange = {},
            onPhotoSelected = {},
            onSaveClick = {},
        )
    }
}
