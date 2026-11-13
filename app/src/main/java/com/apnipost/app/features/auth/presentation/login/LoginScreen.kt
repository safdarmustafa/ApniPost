package com.apnipost.app.features.auth.presentation.login

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apnipost.app.R
import com.apnipost.app.core.i18n.AppLanguage
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.core.theme.AuthGradientBottom
import com.apnipost.app.core.theme.AuthLink
import com.apnipost.app.core.theme.AuthOtpBorder
import com.apnipost.app.core.theme.AuthTextMuted
import com.apnipost.app.core.theme.AuthTextPrimary
import com.apnipost.app.features.auth.presentation.common.AuthLogo
import com.apnipost.app.features.auth.presentation.common.AuthScreenScaffold
import com.apnipost.app.features.auth.presentation.common.AuthScreenSubtitle
import com.apnipost.app.features.auth.presentation.common.AuthScreenTitle
import com.apnipost.app.features.auth.presentation.common.LoginFooter

/**
 * Stateless login screen — same auth chrome as OTP, with phone number + continue content.
 */
@Composable
fun LoginScreen(
    phoneNumber: String,
    onPhoneNumberChange: (String) -> Unit,
    onContinueClick: () -> Unit,
    modifier: Modifier = Modifier,
    isContinueEnabled: Boolean = true,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    countryCode: String = "+91",
    onCountryCodeClick: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onPrivacyPolicyClick: () -> Unit = {},
) {
    AuthScreenScaffold(
        onLanguageClick = {
            val next = if (AppLanguage.currentTag() == AppLanguage.HINDI) {
                AppLanguage.ENGLISH
            } else {
                AppLanguage.HINDI
            }
            AppLanguage.apply(next)
        },
        showLanguageChip = true,
        modifier = modifier,
    ) {
        AuthLogo()

        Spacer(modifier = Modifier.height(20.dp))

        AuthScreenTitle(text = stringResource(R.string.login_title))

        Spacer(modifier = Modifier.height(8.dp))

        AuthScreenSubtitle(text = stringResource(R.string.login_subtitle))

        Spacer(modifier = Modifier.height(28.dp))

        PhoneNumberField(
            phoneNumber = phoneNumber,
            onPhoneNumberChange = onPhoneNumberChange,
            countryCode = countryCode,
            onCountryCodeClick = onCountryCodeClick,
            isError = !errorMessage.isNullOrBlank(),
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth(),
        )

        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage,
                color = ColorError,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        ContinueButton(
            onClick = onContinueClick,
            enabled = isContinueEnabled,
            isLoading = isLoading,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(28.dp))

        LoginFooter(
            onTermsClick = onTermsClick,
            onPrivacyPolicyClick = onPrivacyPolicyClick,
        )
    }
}

private val FieldCornerRadius = 12.dp
private val FieldHeight = 56.dp
private val ColorError = Color(0xFFD32F2F)
private val ButtonCornerRadius = 12.dp
private val ButtonHeight = 52.dp

@Composable
private fun PhoneNumberField(
    phoneNumber: String,
    onPhoneNumberChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    countryCode: String = "+91",
    onCountryCodeClick: () -> Unit = {},
    placeholder: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
) {
    val resolvedPlaceholder = placeholder ?: stringResource(R.string.login_phone_placeholder)
    val keyboardController = LocalSoftwareKeyboardController.current
    val borderColor = when {
        isError -> ColorError
        else -> AuthOtpBorder
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .height(FieldHeight)
                .border(1.5.dp, borderColor, RoundedCornerShape(FieldCornerRadius))
                .clickable(enabled = enabled, onClick = onCountryCodeClick)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = countryCode,
                color = AuthTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        BasicTextField(
            value = phoneNumber,
            onValueChange = { value ->
                onPhoneNumberChange(value)
                // Hide keyboard at 10 digits; keep focus — no auto-submit.
                val digits = value.filter { it.isDigit() }.take(10)
                if (digits.length == 10) {
                    keyboardController?.hide()
                }
            },
            modifier = Modifier
                .weight(1f)
                .height(FieldHeight)
                .border(1.5.dp, borderColor, RoundedCornerShape(FieldCornerRadius))
                .padding(horizontal = 16.dp),
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                color = AuthTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            cursorBrush = SolidColor(AuthLink),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (phoneNumber.isEmpty()) {
                        Text(
                            text = resolvedPlaceholder,
                            color = AuthTextMuted,
                            fontSize = 14.sp,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun ContinueButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
) {
    val label = text ?: stringResource(R.string.login_continue)
    val isEnabled = enabled && !isLoading

    Button(
        onClick = onClick,
        enabled = isEnabled,
        modifier = modifier
            .fillMaxWidth()
            .height(ButtonHeight),
        shape = RoundedCornerShape(ButtonCornerRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = AuthGradientBottom,
            contentColor = Color.White,
            disabledContainerColor = AuthGradientBottom.copy(alpha = 0.4f),
            disabledContentColor = Color.White.copy(alpha = 0.8f),
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            Text(
                text = label,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun LoginScreenPreview() {
    var phoneNumber by remember { mutableStateOf("9876543210") }

    ApniPostTheme {
        LoginScreen(
            phoneNumber = phoneNumber,
            onPhoneNumberChange = { phoneNumber = it },
            onContinueClick = {},
            isContinueEnabled = phoneNumber.isNotBlank(),
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun LoginScreenEmptyPreview() {
    ApniPostTheme {
        LoginScreen(
            phoneNumber = "",
            onPhoneNumberChange = {},
            onContinueClick = {},
            isContinueEnabled = false,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PhoneNumberFieldPreview() {
    ApniPostTheme {
        PhoneNumberField(
            phoneNumber = "9876543210",
            onPhoneNumberChange = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PhoneNumberFieldEmptyPreview() {
    ApniPostTheme {
        PhoneNumberField(
            phoneNumber = "",
            onPhoneNumberChange = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ContinueButtonPreview() {
    ApniPostTheme {
        ContinueButton(onClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun ContinueButtonDisabledPreview() {
    ApniPostTheme {
        ContinueButton(
            onClick = {},
            enabled = false,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ContinueButtonLoadingPreview() {
    ApniPostTheme {
        ContinueButton(
            onClick = {},
            isLoading = true,
        )
    }
}
