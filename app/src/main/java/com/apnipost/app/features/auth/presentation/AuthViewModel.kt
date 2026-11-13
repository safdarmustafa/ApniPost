package com.apnipost.app.features.auth.presentation

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apnipost.app.R
import com.apnipost.app.core.analytics.AnalyticsConstants
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsManager
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.features.auth.data.remote.toUserSession
import com.apnipost.app.features.auth.data.repository.AuthException
import com.apnipost.app.features.auth.data.repository.AuthRepository
import com.apnipost.app.features.subscription.PremiumAccessResolver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthViewModel(
    private val appContext: Context,
    private val repository: AuthRepository = AuthRepository(),
    private val sessionManager: SessionManager? = null,
    initialPhone: String = "",
    startResendTimer: Boolean = false,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(
            phoneNumber = initialPhone,
            normalizedPhone = normalizeIndianPhone(initialPhone).orEmpty(),
        ),
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var resendJob: Job? = null

    init {
        if (startResendTimer && initialPhone.isNotBlank()) {
            // Same path as Resend: OTP screen owns the send-otp call.
            sendOtp()
        }
    }

    fun onPhoneNumberChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(10)
        _uiState.update {
            it.copy(
                phoneNumber = digitsOnly,
                normalizedPhone = normalizeIndianPhone(digitsOnly).orEmpty(),
                errorMessage = "",
                otpSent = false,
            )
        }
    }

    fun onOtpChange(value: String) {
        val filtered = value.filter { it.isDigit() }.take(AuthUiState.OTP_LENGTH)
        _uiState.update {
            it.copy(
                otp = filtered,
                errorMessage = "",
                navigateToHome = false,
                navigateToProfileSetup = false,
            )
        }
    }

    fun sendOtp() {
        if (_uiState.value.isLoading) return

        val phone = _uiState.value.normalizedPhone.ifBlank {
            normalizeIndianPhone(_uiState.value.phoneNumber).orEmpty()
        }
        if (phone.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = appContext.getString(R.string.error_valid_indian_mobile))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = "",
                    otpSent = false,
                    normalizedPhone = phone,
                )
            }
            repository.sendOtp(phone)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            otpSent = true,
                            normalizedPhone = phone,
                            errorMessage = "",
                        )
                    }
                    startResendCountdown()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.toUserMessage(),
                        )
                    }
                }
        }
    }

    fun verifyOtp() {
        val state = _uiState.value
        val phone = state.normalizedPhone
        val otp = state.otp
        if (phone.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = appContext.getString(R.string.error_missing_phone_go_back))
            }
            return
        }
        if (otp.length != AuthUiState.OTP_LENGTH) {
            _uiState.update {
                it.copy(errorMessage = appContext.getString(R.string.error_enter_otp))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = "",
                    navigateToHome = false,
                    navigateToProfileSetup = false,
                )
            }

            val verifyResult = repository.verifyOtp(phone, otp)
            if (verifyResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = verifyResult.exceptionOrNull().toUserMessage(),
                    )
                }
                return@launch
            }

            // Keep loading while complete-login runs.
            repository.completeLogin(phone)
                .onSuccess { data ->
                    var isPremium = false
                    if (!data.isNewUser) {
                        val user = data.user
                        if (user == null) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    errorMessage = appContext.getString(
                                        R.string.error_invalid_complete_login,
                                    ),
                                )
                            }
                            return@onSuccess
                        }
                        val manager = sessionManager
                        if (manager == null) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    errorMessage = appContext.getString(
                                        R.string.error_session_unavailable,
                                    ),
                                )
                            }
                            return@onSuccess
                        }
                        manager.saveSession(user.toUserSession())
                        // Keep loading through the Premium check so Verify never
                        // looks idle while Home vs Subscription is decided.
                        isPremium = PremiumAccessResolver.isPremiumActive(manager)
                    }

                    // Authenticated (new or returning) — phone OTP is the only method today.
                    AnalyticsManager.track(
                        AnalyticsEvent.LoginSuccess(method = AnalyticsConstants.Method.PHONE),
                    )
                    data.user?.id?.let { userId ->
                        AnalyticsManager.identify(userId.toString())
                    }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "",
                            navigateToHome = !data.isNewUser,
                            isPremium = isPremium,
                            navigateToProfileSetup = data.isNewUser,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.toUserMessage(),
                        )
                    }
                }
        }
    }

    fun resendOtp() {
        if (!_uiState.value.canResend) return
        _uiState.update {
            it.copy(
                otp = "",
                navigateToHome = false,
                navigateToProfileSetup = false,
            )
        }
        sendOtp()
    }

    fun consumeOtpSent() {
        _uiState.update { it.copy(otpSent = false) }
    }

    fun consumeNavigation() {
        _uiState.update {
            it.copy(
                navigateToHome = false,
                navigateToProfileSetup = false,
            )
        }
    }

    private fun startResendCountdown() {
        resendJob?.cancel()
        resendJob = viewModelScope.launch {
            _uiState.update { it.copy(resendSecondsRemaining = AuthUiState.RESEND_DELAY_SECONDS) }
            while (_uiState.value.resendSecondsRemaining > 0) {
                delay(1_000)
                _uiState.update {
                    it.copy(resendSecondsRemaining = (it.resendSecondsRemaining - 1).coerceAtLeast(0))
                }
            }
        }
    }

    private fun Throwable?.toUserMessage(): String {
        val message = (this as? AuthException)?.message
            ?: this?.message
            ?: return appContext.getString(R.string.error_generic)
        if (isOfflineOrNetworkFailure(message, this)) {
            return appContext.getString(R.string.error_network_check)
        }
        // Never surface raw HTTP/URL/timeout traces on auth screens.
        if (message.contains("http", ignoreCase = true) ||
            message.contains("supabase", ignoreCase = true) ||
            message.contains("request_timeout", ignoreCase = true) ||
            message.contains("url=", ignoreCase = true)
        ) {
            return appContext.getString(R.string.error_network_check)
        }
        if (message.length > 120) {
            return appContext.getString(R.string.error_generic)
        }
        return message
    }

    private fun isOfflineOrNetworkFailure(message: String, error: Throwable?): Boolean {
        val parts = buildList {
            add(message)
            error?.javaClass?.simpleName?.let { add(it) }
            error?.cause?.message?.let { add(it) }
            error?.cause?.javaClass?.simpleName?.let { add(it) }
        }
        val haystack = parts.joinToString(" ").lowercase()
        return haystack.contains("unable to resolve host") ||
            haystack.contains("no address associated with hostname") ||
            haystack.contains("unknownhost") ||
            haystack.contains("failed to connect") ||
            haystack.contains("network is unreachable") ||
            haystack.contains("network error") ||
            haystack.contains("timeout") ||
            haystack.contains("timed out") ||
            haystack.contains("connection reset") ||
            haystack.contains("connection refused") ||
            haystack.contains("socketexception") ||
            haystack.contains("connectexception") ||
            haystack.contains("httprequesttimeoutexception")
    }

    class Factory(
        private val appContext: Context,
        private val initialPhone: String = "",
        private val startResendTimer: Boolean = false,
        private val repository: AuthRepository = AuthRepository(),
        private val sessionManager: SessionManager? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
                return AuthViewModel(
                    appContext = appContext.applicationContext,
                    repository = repository,
                    sessionManager = sessionManager,
                    initialPhone = initialPhone,
                    startResendTimer = startResendTimer,
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }
}

/**
 * Mirrors backend `normalizeIndianPhone` — returns 10-digit form or null.
 */
fun normalizeIndianPhone(input: String): String? {
    var digits = input.trim().replace(Regex("[\\s-]"), "")

    when {
        digits.startsWith("+91") -> digits = digits.drop(3)
        digits.startsWith("91") && digits.length == 12 -> digits = digits.drop(2)
        digits.startsWith("0") && digits.length == 11 -> digits = digits.drop(1)
    }

    val indianMobile = Regex("^[6-9]\\d{9}$")
    return if (indianMobile.matches(digits)) digits else null
}
