package com.apnipost.app.features.subscription.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.core.session.model.SubscriptionStatus
import com.apnipost.app.features.subscription.checkout.SubscriptionCheckoutBridge
import com.apnipost.app.features.subscription.data.remote.CreateSubscriptionData
import com.apnipost.app.features.subscription.data.repository.SubscriptionRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubscriptionUiState(
    val isPremium: Boolean = false,
    val status: String? = null,
    val isLoading: Boolean = false,
    val isVerifying: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val checkoutReady: CheckoutSession? = null,
    val premiumUnlocked: Boolean = false,
)

data class CheckoutSession(
    val subscriptionId: String,
    val subscriptionSessionId: String,
)

/**
 * Orchestrates create-subscription → Cashfree Checkout → subscription-status.
 * Premium is unlocked only after backend confirms isPremium=true.
 */
class SubscriptionViewModel(
    private val phone: String,
    private val sessionManager: SessionManager,
    private val repository: SubscriptionRepository = SubscriptionRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionUiState())
    val uiState: StateFlow<SubscriptionUiState> = _uiState.asStateFlow()

    init {
        refreshStatus(showLoading = true)
        observeCheckoutEvents()
    }

    fun consumeError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeInfo() {
        _uiState.update { it.copy(infoMessage = null) }
    }

    fun consumeCheckoutReady() {
        _uiState.update { it.copy(checkoutReady = null) }
    }

    fun consumePremiumUnlocked() {
        _uiState.update { it.copy(premiumUnlocked = false) }
    }

    fun refreshStatus(showLoading: Boolean = false) {
        if (phone.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "फ़ोन नंबर नहीं मिला। कृपया फिर से लॉगिन करें।")
            }
            return
        }
        viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            repository.getSubscriptionStatus(phone)
                .onSuccess { data ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isPremium = data.isPremium,
                            status = data.status,
                            errorMessage = null,
                        )
                    }
                    if (data.isPremium) {
                        persistPremiumSession()
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "सब्सक्रिप्शन स्थिति लोड नहीं हो सकी।",
                        )
                    }
                }
        }
    }

    fun onContinueClick() {
        if (phone.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "फ़ोन नंबर नहीं मिला। कृपया फिर से लॉगिन करें।")
            }
            return
        }
        if (_uiState.value.isLoading || _uiState.value.isVerifying) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, errorMessage = null, infoMessage = null)
            }

            repository.createSubscription(phone)
                .onSuccess { data ->
                    handleCreateSubscriptionResult(data)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message
                                ?: "सब्सक्रिप्शन शुरू नहीं हो सका। कृपया फिर कोशिश करें।",
                        )
                    }
                }
        }
    }

    fun onCheckoutLaunchFailed(message: String) {
        _uiState.update {
            it.copy(
                isLoading = false,
                isVerifying = false,
                errorMessage = message.ifBlank { "पेमेंट चेकआउट नहीं खुल सका।" },
            )
        }
    }

    private suspend fun handleCreateSubscriptionResult(data: CreateSubscriptionData) {
        if (data.alreadyExists) {
            when (data.status?.lowercase()) {
                "active" -> {
                    _uiState.update { it.copy(isLoading = false) }
                    verifyPremiumFromBackend(showSuccess = true)
                }
                "pending" -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isVerifying = true,
                            infoMessage = "पेमेंट की पुष्टि हो रही है। कृपया प्रतीक्षा करें…",
                        )
                    }
                    verifyPremiumFromBackend(showSuccess = true)
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            infoMessage = "इस अकाउंट पर सब्सक्रिप्शन पहले से मौजूद है।",
                        )
                    }
                    refreshStatus()
                }
            }
            return
        }

        val subscriptionId = data.subscription_id?.takeIf { it.isNotBlank() }
        val sessionId = data.subscription_session_id?.takeIf { it.isNotBlank() }
        if (subscriptionId == null || sessionId == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = "चेकआउट सेशन अधूरा है। कृपया फिर कोशिश करें।",
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoading = false,
                checkoutReady = CheckoutSession(
                    subscriptionId = subscriptionId,
                    subscriptionSessionId = sessionId,
                ),
            )
        }
    }

    private fun observeCheckoutEvents() {
        viewModelScope.launch {
            SubscriptionCheckoutBridge.events.collect { event ->
                when (event) {
                    is SubscriptionCheckoutBridge.Event.Verify -> {
                        _uiState.update {
                            it.copy(
                                isVerifying = true,
                                infoMessage = "आपके पेमेंट की पुष्टि हो रही है…",
                                errorMessage = null,
                            )
                        }
                        verifyPremiumFromBackend(showSuccess = true)
                    }
                    is SubscriptionCheckoutBridge.Event.Failure -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isVerifying = false,
                                errorMessage = event.message,
                            )
                        }
                        // Still refresh — webhook may have activated despite SDK cancel path.
                        refreshStatus()
                    }
                }
            }
        }
    }

    /**
     * Polls subscription-status until Premium is active or attempts are exhausted.
     * Never unlocks Premium from Cashfree SDK callbacks alone.
     */
    private suspend fun verifyPremiumFromBackend(showSuccess: Boolean) {
        _uiState.update { it.copy(isVerifying = true) }

        var unlocked = false
        repeat(STATUS_POLL_ATTEMPTS) { attempt ->
            val result = repository.getSubscriptionStatus(phone)
            result.onSuccess { data ->
                _uiState.update {
                    it.copy(
                        isPremium = data.isPremium,
                        status = data.status,
                    )
                }
                if (data.isPremium) {
                    unlocked = true
                    persistPremiumSession()
                    _uiState.update {
                        it.copy(
                            isVerifying = false,
                            isLoading = false,
                            premiumUnlocked = showSuccess,
                            infoMessage = null,
                            errorMessage = null,
                        )
                    }
                    return
                }
            }
            if (attempt < STATUS_POLL_ATTEMPTS - 1) {
                delay(STATUS_POLL_DELAY_MS)
            }
        }

        if (!unlocked) {
            _uiState.update {
                it.copy(
                    isVerifying = false,
                    isLoading = false,
                    infoMessage = "पेमेंट मिल गया है। पुष्टि होते ही प्रीमियम सक्रिय हो जाएगा। कृपया थोड़ी देर बाद फिर कोशिश करें।",
                )
            }
        }
    }

    private suspend fun persistPremiumSession() {
        val current = sessionManager.currentSession() ?: return
        if (current.subscriptionStatus == SubscriptionStatus.ACTIVE) return
        sessionManager.saveSession(
            current.copy(
                subscriptionStatus = SubscriptionStatus.ACTIVE,
                lastSyncedAt = System.currentTimeMillis(),
            ),
        )
    }

    class Factory(
        private val phone: String,
        private val sessionManager: SessionManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SubscriptionViewModel(
                phone = phone,
                sessionManager = sessionManager,
            ) as T
        }
    }

    companion object {
        private const val STATUS_POLL_ATTEMPTS = 8
        private const val STATUS_POLL_DELAY_MS = 1_500L
    }
}
