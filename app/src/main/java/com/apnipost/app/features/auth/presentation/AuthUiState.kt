package com.apnipost.app.features.auth.presentation

data class AuthUiState(
    val phoneNumber: String = "",
    /** 10-digit Indian mobile used for Edge Function calls and navigation. */
    val normalizedPhone: String = "",
    val otp: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String = "",
    /** One-shot flag: Login navigates to OTP when true. */
    val otpSent: Boolean = false,
    /** One-shot: existing user → Home after complete-login. */
    val navigateToHome: Boolean = false,
    /** Premium result resolved before [navigateToHome]; picks Home vs Subscription. */
    val isPremium: Boolean = false,
    /** One-shot: new user → Profile Setup after complete-login. */
    val navigateToProfileSetup: Boolean = false,
    val resendSecondsRemaining: Int = 0,
) {
    val canResend: Boolean
        get() = resendSecondsRemaining <= 0 && !isLoading

    val isPhoneValid: Boolean
        get() = normalizedPhone.length == 10

    val isOtpComplete: Boolean
        get() = otp.length == OTP_LENGTH

    companion object {
        const val OTP_LENGTH = 6
        const val RESEND_DELAY_SECONDS = 30
    }
}
