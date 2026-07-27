package com.example.apnipost.features.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.apnipost.core.session.manager.SessionManager
import com.example.apnipost.features.auth.data.remote.toUserSession
import com.example.apnipost.features.auth.data.repository.AuthException
import com.example.apnipost.features.auth.data.repository.AuthRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthViewModel(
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
            startResendCountdown()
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
        val phone = _uiState.value.normalizedPhone.ifBlank {
            normalizeIndianPhone(_uiState.value.phoneNumber).orEmpty()
        }
        if (phone.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Please enter a valid Indian mobile number.")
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
            _uiState.update { it.copy(errorMessage = "Missing phone number. Go back and try again.") }
            return
        }
        if (otp.length != AuthUiState.OTP_LENGTH) {
            _uiState.update { it.copy(errorMessage = "Please enter the 6-digit OTP.") }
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
                    if (!data.isNewUser) {
                        val user = data.user
                        if (user == null) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    errorMessage = "Invalid complete-login response.",
                                )
                            }
                            return@onSuccess
                        }
                        val manager = sessionManager
                        if (manager == null) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    errorMessage = "Session is unavailable.",
                                )
                            }
                            return@onSuccess
                        }
                        val sessionToSave = user.toUserSession()
                        com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                            "1_BEFORE_SAVE (complete-login)",
                            sessionToSave.profilePhoto,
                            "id=${sessionToSave.id} name='${sessionToSave.name}'",
                        )
                        manager.saveSession(sessionToSave)
                        val roundTrip = manager.currentSession()
                        com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                            "2_AFTER_DATASTORE_READ (complete-login)",
                            roundTrip?.profilePhoto,
                            "id=${roundTrip?.id} name='${roundTrip?.name}' isNull=${roundTrip == null}",
                        )
                    }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "",
                            navigateToHome = !data.isNewUser,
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
        return (this as? AuthException)?.message
            ?: this?.message
            ?: "Something went wrong. Please try again."
    }

    class Factory(
        private val initialPhone: String = "",
        private val startResendTimer: Boolean = false,
        private val repository: AuthRepository = AuthRepository(),
        private val sessionManager: SessionManager? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
                return AuthViewModel(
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
