package com.example.apnipost.features.auth.presentation.otp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.apnipost.R
import com.example.apnipost.core.theme.ApniPostTheme
import com.example.apnipost.core.theme.AuthGradientBottom
import com.example.apnipost.core.theme.AuthLink
import com.example.apnipost.core.theme.AuthOtpBorder
import com.example.apnipost.core.theme.AuthTextMuted
import com.example.apnipost.core.theme.AuthTextPrimary
import com.example.apnipost.features.auth.presentation.common.AuthLogo
import com.example.apnipost.features.auth.presentation.common.AuthScreenScaffold
import com.example.apnipost.features.auth.presentation.common.AuthScreenSubtitle
import com.example.apnipost.features.auth.presentation.common.AuthScreenTitle
import com.example.apnipost.features.auth.presentation.common.LoginFooter

private val ColorError = Color(0xFFD32F2F)
private val ColorSuccess = Color(0xFF2E7D32)
private val ButtonCornerRadius = 12.dp
private val ButtonHeight = 52.dp

/**
 * Stateless OTP verification screen.
 * Shares [AuthScreenScaffold] with Login so both screens stay visually identical.
 */
@Composable
fun OtpScreen(
    otp: String,
    onOtpChange: (String) -> Unit,
    onVerifyClick: () -> Unit,
    isVerifyEnabled: Boolean,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    isVerified: Boolean = false,
    resendSecondsRemaining: Int = 0,
    onResendClick: () -> Unit = {},
    onLanguageClick: () -> Unit = {},
    onTermsClick: () -> Unit = {},
    onPrivacyPolicyClick: () -> Unit = {},
) {
    AuthScreenScaffold(
        onLanguageClick = onLanguageClick,
        modifier = modifier,
    ) {
        AuthLogo()

        Spacer(modifier = Modifier.height(20.dp))

        AuthScreenTitle(text = stringResource(R.string.otp_title))

        Spacer(modifier = Modifier.height(8.dp))

        AuthScreenSubtitle(text = stringResource(R.string.otp_subtitle))

        Spacer(modifier = Modifier.height(28.dp))

        OtpCodeField(
            otp = otp,
            onOtpChange = onOtpChange,
            enabled = !isLoading && !isVerified,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        )

        if (!errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = errorMessage,
                color = ColorError,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (isVerified) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.otp_verified),
                color = ColorSuccess,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        VerifyButton(
            onClick = onVerifyClick,
            enabled = isVerifyEnabled && !isVerified,
            isLoading = isLoading,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(16.dp))

        ResendRow(
            resendSecondsRemaining = resendSecondsRemaining,
            enabled = resendSecondsRemaining <= 0 && !isLoading && !isVerified,
            onResendClick = onResendClick,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(28.dp))

        LoginFooter(
            onTermsClick = onTermsClick,
            onPrivacyPolicyClick = onPrivacyPolicyClick,
        )
    }
}

@Composable
private fun VerifyButton(
    onClick: () -> Unit,
    enabled: Boolean,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
) {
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
                text = stringResource(R.string.otp_verify),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ResendRow(
    resendSecondsRemaining: Int,
    enabled: Boolean,
    onResendClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (resendSecondsRemaining > 0) {
            Text(
                text = stringResource(R.string.otp_resend_in, resendSecondsRemaining),
                color = AuthTextMuted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = stringResource(R.string.otp_resend),
                color = if (enabled) AuthLink else AuthTextMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable(enabled = enabled, onClick = onResendClick),
            )
        }
    }
}

@Composable
private fun OtpCodeField(
    otp: String,
    onOtpChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    otpLength: Int = 6,
    enabled: Boolean = true,
) {
    BasicTextField(
        value = otp,
        onValueChange = { value ->
            val filtered = value.filter { it.isDigit() }.take(otpLength)
            onOtpChange(filtered)
        },
        modifier = modifier,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        cursorBrush = SolidColor(AuthLink),
        decorationBox = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(otpLength) { index ->
                    val char = otp.getOrNull(index)?.toString().orEmpty()
                    OtpDigitBox(
                        digit = char,
                        isFocused = enabled && otp.length == index,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f),
                    )
                }
            }
        },
    )
}

@Composable
private fun OtpDigitBox(
    digit: String,
    isFocused: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(
                width = 1.5.dp,
                color = if (isFocused) AuthLink else AuthOtpBorder,
                shape = RoundedCornerShape(12.dp),
            )
            .background(Color.White, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = digit,
            style = TextStyle(
                color = AuthTextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun OtpScreenPreview() {
    var otp by remember { mutableStateOf("7477") }

    ApniPostTheme {
        OtpScreen(
            otp = otp,
            onOtpChange = { otp = it },
            onVerifyClick = {},
            isVerifyEnabled = otp.length == 4,
            resendSecondsRemaining = 25,
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun OtpScreenEmptyPreview() {
    ApniPostTheme {
        OtpScreen(
            otp = "",
            onOtpChange = {},
            onVerifyClick = {},
            isVerifyEnabled = false,
            resendSecondsRemaining = 0,
        )
    }
}
