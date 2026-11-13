package com.apnipost.app.features.subscription.presentation

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apnipost.app.R
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsManager
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.core.session.model.SubscriptionStatus
import com.apnipost.app.features.subscription.checkout.SubscriptionCheckoutBridge
import com.apnipost.app.features.subscription.data.remote.CreateSubscriptionData
import com.apnipost.app.features.subscription.data.repository.SubscriptionRepository
import kotlinx.coroutines.Job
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
    /** True after UPI Intent is launched until Verify or Failure callback (or launch fail). */
    val isCheckoutInProgress: Boolean = false,
    /** In-flight cancel-subscription (Cancel Auto Renewal). */
    val isCancellingAutoRenewal: Boolean = false,
    /** Cashfree cancel / checkout failure — Retry Payment / Not Now modal. */
    val showPaymentCancelled: Boolean = false,
    /** Localized via [androidx.compose.ui.res.stringResource] in the UI. */
    @StringRes val errorMessageRes: Int? = null,
    @StringRes val infoMessageRes: Int? = null,
    /** One-shot toast after Cashfree Failure/Cancel (Screen shows Toast). */
    @StringRes val toastMessageRes: Int? = null,
    val toastNonce: Long = 0L,
    /** Show installed-UPI-app picker for the cached subscription session. */
    val showUpiAppPicker: Boolean = false,
    /**
     * One-shot: AppNavHost launches Subscription UPI Intent then [consumeUpiIntentReady].
     */
    val upiIntentReady: UpiIntentLaunch? = null,
    val premiumUnlocked: Boolean = false,
)

data class CheckoutSession(
    val subscriptionId: String,
    val subscriptionSessionId: String,
)

/** Selected UPI app + existing Cashfree subscription session for Intent launch. */
data class UpiIntentLaunch(
    val subscriptionId: String,
    val subscriptionSessionId: String,
    val upiAppPackageName: String,
)

/**
 * Orchestrates create-subscription → UPI app selection → Cashfree Subscription UPI Intent
 * → subscription-status. Premium is unlocked only after backend confirms isPremium=true.
 */
class SubscriptionViewModel(
    private val phone: String,
    private val sessionManager: SessionManager,
    private val repository: SubscriptionRepository = SubscriptionRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionUiState())
    val uiState: StateFlow<SubscriptionUiState> = _uiState.asStateFlow()

    /**
     * Last Cashfree checkout session from a successful create-subscription.
     * Reused on Retry / pending so we reopen checkout without creating a duplicate.
     */
    private var lastCheckoutSession: CheckoutSession? = null

    /** In-flight success verification; cancelled immediately on Failure/Cancel. */
    private var premiumVerifyJob: Job? = null

    /** In-flight create-subscription; cancelled on Failure so late results cannot re-arm checkout. */
    private var createSubscriptionJob: Job? = null

    /**
     * True only between an explicit Continue/Retry tap and Failure / launch settle.
     * Prevents late create results from setting isCheckoutInProgress without a user tap.
     */
    private var userCheckoutArmed: Boolean = false

    /** Guard so each Cashfree launch records at most one payment_initiated. */
    private var paymentInitiatedForSessionId: String? = null

    /** True after payment_initiated until success or failure is recorded. */
    private var awaitingPaymentOutcome: Boolean = false

    /** Last known plan_type from subscription-status (fallback: monthly). */
    private var lastPlanType: String = DEFAULT_PLAN_TYPE

    init {
        refreshStatus(showLoading = true)
        observeCheckoutEvents()
    }

    fun consumeError() {
        _uiState.update { it.copy(errorMessageRes = null) }
    }

    fun consumeInfo() {
        _uiState.update { it.copy(infoMessageRes = null) }
    }

    fun consumeUpiIntentReady() {
        _uiState.update { it.copy(upiIntentReady = null) }
    }

    fun consumePremiumUnlocked() {
        _uiState.update { it.copy(premiumUnlocked = false) }
    }

    /**
     * User dismissed the UPI picker without paying. Session remains cached for Retry.
     */
    fun onUpiPickerDismissed() {
        userCheckoutArmed = false
        _uiState.update {
            it.copy(
                showUpiAppPicker = false,
                upiIntentReady = null,
                isCheckoutInProgress = false,
                isLoading = false,
            )
        }
    }

    /**
     * No installed UPI apps that can handle Intent. Safe idle + error; no Premium.
     */
    fun onNoUpiAppsAvailable() {
        userCheckoutArmed = false
        _uiState.update {
            it.copy(
                showUpiAppPicker = false,
                upiIntentReady = null,
                isCheckoutInProgress = false,
                isLoading = false,
                errorMessageRes = R.string.sub_msg_no_upi_app,
                infoMessageRes = null,
            )
        }
    }

    /**
     * User picked an installed UPI app. Reuses [lastCheckoutSession] — no new create-subscription.
     */
    fun onUpiAppSelected(upiAppPackageName: String) {
        val packageName = upiAppPackageName.trim()
        if (packageName.isEmpty()) return
        val session = lastCheckoutSession
        if (session == null) {
            userCheckoutArmed = false
            _uiState.update {
                it.copy(
                    showUpiAppPicker = false,
                    upiIntentReady = null,
                    isCheckoutInProgress = false,
                    errorMessageRes = R.string.sub_msg_session_expired,
                )
            }
            return
        }
        if (_uiState.value.isCheckoutInProgress) {
            return
        }

        _uiState.update {
            it.copy(
                showUpiAppPicker = false,
                errorMessageRes = null,
                infoMessageRes = null,
                isLoading = false,
                isVerifying = false,
                isCheckoutInProgress = true,
                upiIntentReady = UpiIntentLaunch(
                    subscriptionId = session.subscriptionId,
                    subscriptionSessionId = session.subscriptionSessionId,
                    upiAppPackageName = packageName,
                ),
            )
        }
        trackPaymentInitiated(session.subscriptionSessionId)
    }

    fun refreshStatus(showLoading: Boolean = false) {
        if (phone.isBlank()) {
            _uiState.update {
                it.copy(errorMessageRes = R.string.sub_msg_phone_missing)
            }
            return
        }
        viewModelScope.launch {
            if (showLoading) {
                _uiState.update {
                    it.copy(isLoading = true, errorMessageRes = null, infoMessageRes = null)
                }
            }
            repository.getSubscriptionStatus(phone)
                .onSuccess { data ->
                    data.plan_type?.takeIf { it.isNotBlank() }?.let { lastPlanType = it }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isPremium = data.isPremium,
                            status = data.status,
                            errorMessageRes = null,
                            showPaymentCancelled = if (data.isPremium) false else it.showPaymentCancelled,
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
                            errorMessageRes = hinglishFromThrowable(error, R.string.sub_msg_status_load_fail),
                        )
                    }
                }
        }
    }

    /**
     * Cancel Auto Renewal via cancel-subscription Edge Function.
     * Does NOT mutate Premium / subscription state locally — refreshStatus is source of truth.
     */
    fun onCancelAutoRenewal() {
        if (phone.isBlank()) {
            _uiState.update {
                it.copy(errorMessageRes = R.string.sub_msg_phone_missing)
            }
            return
        }
        if (_uiState.value.isCancellingAutoRenewal) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCancellingAutoRenewal = true,
                    errorMessageRes = null,
                    infoMessageRes = null,
                )
            }
            try {
                repository.cancelSubscription(phone)
                    .onSuccess {
                        _uiState.update {
                            it.copy(
                                infoMessageRes = R.string.sub_msg_cancel_submitted,
                                toastMessageRes = R.string.sub_msg_cancel_submitted,
                                toastNonce = it.toastNonce + 1,
                            )
                        }
                        // Backend + webhook remain source of truth.
                        refreshStatus()
                    }
                    .onFailure { error ->
                        val message = hinglishFromThrowable(error, R.string.sub_msg_cancel_fail)
                        _uiState.update {
                            it.copy(
                                errorMessageRes = message,
                                toastMessageRes = message,
                                toastNonce = it.toastNonce + 1,
                            )
                        }
                    }
            } finally {
                _uiState.update { it.copy(isCancellingAutoRenewal = false) }
            }
        }
    }

    fun onContinueClick() {
        if (phone.isBlank()) {
            _uiState.update {
                it.copy(errorMessageRes = R.string.sub_msg_phone_missing)
            }
            return
        }
        val state = _uiState.value
        if (state.isLoading || state.isVerifying || state.isCheckoutInProgress) return

        // User explicitly pressed Continue — only now may Verify be accepted again.
        armCheckoutForUserTap()

        // Pending subscription already created — reopen cached Cashfree session (no duplicate).
        if (relaunchCachedCheckout()) return

        createSubscriptionJob?.cancel()
        createSubscriptionJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessageRes = null,
                    infoMessageRes = null,
                    showPaymentCancelled = false,
                )
            }

            repository.createSubscription(phone)
                .onSuccess { data ->
                    handleCreateSubscriptionResult(data)
                }
                .onFailure { error ->
                    userCheckoutArmed = false
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessageRes = hinglishFromThrowable(error, R.string.sub_msg_create_fail),
                            showPaymentCancelled = false,
                        )
                    }
                }
        }
    }

    /** Dismiss cancel modal only — return to default subscription CTA. */
    fun onNotNowClick() {
        _uiState.update {
            it.copy(
                showPaymentCancelled = false,
                errorMessageRes = null,
                infoMessageRes = null,
                isLoading = false,
                isVerifying = false,
                isCheckoutInProgress = false,
            )
        }
    }

    /**
     * Retry from cancel modal: clear cancel UI, reopen existing Cashfree checkout.
     * Does not create a new subscription when a cached session exists.
     */
    fun onRetryPaymentClick() {
        if (phone.isBlank()) {
            _uiState.update {
                it.copy(
                    showPaymentCancelled = false,
                    errorMessageRes = R.string.sub_msg_phone_missing,
                )
            }
            return
        }
        val state = _uiState.value
        if (state.isLoading || state.isVerifying || state.isCheckoutInProgress) return

        _uiState.update {
            it.copy(
                showPaymentCancelled = false,
                errorMessageRes = null,
                infoMessageRes = null,
                isLoading = false,
                isVerifying = false,
            )
        }

        // User explicitly pressed Retry — only now may Verify be accepted again.
        armCheckoutForUserTap()

        if (relaunchCachedCheckout()) return

        // No cached session — fall back to create-subscription (first-time / process death).
        onContinueClick()
    }

    /**
     * Kept so existing AppNavHost wiring compiles. Status Check UI removed.
     */
    fun onStatusCheckClick() = Unit

    fun onCheckoutLaunchFailed(@Suppress("UNUSED_PARAMETER") message: String) {
        userCheckoutArmed = false
        trackPaymentFailed(message.ifBlank { "checkout_open_fail" })
        _uiState.update {
            it.copy(
                isLoading = false,
                isVerifying = false,
                isCheckoutInProgress = false,
                showUpiAppPicker = false,
                upiIntentReady = null,
                showPaymentCancelled = false,
                errorMessageRes = R.string.sub_msg_checkout_open_fail,
                infoMessageRes = null,
            )
        }
    }

    /**
     * Only Continue / Retry may clear Failure suppression and arm a new Cashfree launch.
     */
    private fun armCheckoutForUserTap() {
        ignoreVerifyUntilNextCheckout = false
        userCheckoutArmed = true
    }

    /**
     * Re-opens the UPI app picker for [lastCheckoutSession] (no new create-subscription).
     * @return true if a cached session was shown.
     */
    private fun relaunchCachedCheckout(): Boolean {
        val cached = lastCheckoutSession ?: return false
        if (!userCheckoutArmed) {
            return false
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                isVerifying = false,
                isCheckoutInProgress = false,
                showPaymentCancelled = false,
                errorMessageRes = null,
                infoMessageRes = null,
                upiIntentReady = null,
                showUpiAppPicker = true,
            )
        }
        return true
    }

    private suspend fun handleCreateSubscriptionResult(data: CreateSubscriptionData) {
        // Late create after Failure/Cancel must not re-arm checkout or clear ignore.
        if (!userCheckoutArmed || ignoreVerifyUntilNextCheckout) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isVerifying = false,
                    isCheckoutInProgress = false,
                    upiIntentReady = null,
                    showUpiAppPicker = false,
                )
            }
            return
        }

        if (data.alreadyExists) {
            when (data.status?.lowercase()) {
                "active" -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessageRes = null,
                            infoMessageRes = null,
                            showPaymentCancelled = false,
                            showUpiAppPicker = false,
                            upiIntentReady = null,
                        )
                    }
                    verifyPremiumFromBackend(showSuccess = true)
                }
                "pending" -> {
                    // Reopen UPI picker for cached session — do NOT verify-only.
                    if (relaunchCachedCheckout()) return
                    userCheckoutArmed = false
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isVerifying = false,
                            isCheckoutInProgress = false,
                            showPaymentCancelled = false,
                            showUpiAppPicker = false,
                            upiIntentReady = null,
                            errorMessageRes = R.string.sub_msg_session_expired,
                            infoMessageRes = null,
                        )
                    }
                }
                else -> {
                    userCheckoutArmed = false
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessageRes = null,
                            infoMessageRes = R.string.sub_msg_already_exists,
                            showPaymentCancelled = false,
                            showUpiAppPicker = false,
                            upiIntentReady = null,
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
            userCheckoutArmed = false
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isCheckoutInProgress = false,
                    showPaymentCancelled = false,
                    showUpiAppPicker = false,
                    upiIntentReady = null,
                    errorMessageRes = R.string.sub_msg_session_incomplete,
                )
            }
            return
        }

        val session = CheckoutSession(
            subscriptionId = subscriptionId,
            subscriptionSessionId = sessionId,
        )
        lastCheckoutSession = session

        // Show UPI picker; Intent launches only after the user selects an app.
        _uiState.update {
            it.copy(
                isLoading = false,
                isVerifying = false,
                isCheckoutInProgress = false,
                showPaymentCancelled = false,
                errorMessageRes = null,
                infoMessageRes = null,
                upiIntentReady = null,
                showUpiAppPicker = true,
            )
        }
    }

    private fun observeCheckoutEvents() {
        viewModelScope.launch {
            SubscriptionCheckoutBridge.events.collect { event ->
                when (event) {
                    is SubscriptionCheckoutBridge.Event.Verify -> {
                        // Stale Verify after Failure/Cancel must not re-lock Continue (~12s poll).
                        if (ignoreVerifyUntilNextCheckout) {
                            return@collect
                        }
                        premiumVerifyJob?.cancel()
                        premiumVerifyJob = viewModelScope.launch {
                            // Re-check: Failure may have won the race after this job was scheduled.
                            if (ignoreVerifyUntilNextCheckout) {
                                return@launch
                            }
                            _uiState.update {
                                it.copy(
                                    isCheckoutInProgress = false,
                                    isVerifying = true,
                                    infoMessageRes = R.string.sub_msg_verifying,
                                    errorMessageRes = null,
                                    showPaymentCancelled = false,
                                )
                            }
                            verifyPremiumFromBackend(showSuccess = true)
                        }
                    }
                    is SubscriptionCheckoutBridge.Event.Failure -> {
                        // Stop ALL CTA loading. Stay idle until user taps Continue again.
                        ignoreVerifyUntilNextCheckout = true
                        userCheckoutArmed = false
                        createSubscriptionJob?.cancel()
                        createSubscriptionJob = null
                        premiumVerifyJob?.cancel()
                        premiumVerifyJob = null
                        val toast = toastForCheckoutFailure(event.message)
                        trackPaymentFailed(event.message.ifBlank { "payment_failed" })
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isVerifying = false,
                                isCheckoutInProgress = false,
                                showUpiAppPicker = false,
                                upiIntentReady = null,
                                showPaymentCancelled = false,
                                errorMessageRes = null,
                                infoMessageRes = null,
                                toastMessageRes = toast,
                                toastNonce = System.currentTimeMillis(),
                            )
                        }
                        refreshStatusAfterPaymentCancelled()
                    }
                }
            }
        }
    }

    /**
     * After cancel/fail: check if webhook already activated Premium.
     * Does not set loading / modal — CTA stays ready for immediate retry.
     */
    private fun refreshStatusAfterPaymentCancelled() {
        if (phone.isBlank()) {
            return
        }
        viewModelScope.launch {
            try {
                repository.getSubscriptionStatus(phone)
                    .onSuccess { data ->
                        data.plan_type?.takeIf { it.isNotBlank() }?.let { lastPlanType = it }
                        if (data.isPremium) {
                            persistPremiumSession()
                            trackPaymentSuccess(planType = lastPlanType)
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    isVerifying = false,
                                    isCheckoutInProgress = false,
                                    isPremium = true,
                                    status = data.status,
                                    showPaymentCancelled = false,
                                    premiumUnlocked = true,
                                    errorMessageRes = null,
                                    infoMessageRes = null,
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    isVerifying = false,
                                    isCheckoutInProgress = false,
                                    isPremium = false,
                                    status = data.status,
                                    showPaymentCancelled = false,
                                    errorMessageRes = null,
                                    infoMessageRes = null,
                                )
                            }
                        }
                    }
                    .onFailure {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isVerifying = false,
                                isCheckoutInProgress = false,
                                showPaymentCancelled = false,
                                errorMessageRes = null,
                                infoMessageRes = null,
                            )
                        }
                    }
            } finally {
            }
        }
    }

    /**
     * Polls subscription-status until Premium is active or attempts are exhausted.
     * Never unlocks Premium from Cashfree SDK callbacks alone.
     */
    private suspend fun verifyPremiumFromBackend(showSuccess: Boolean) {
        _uiState.update {
            it.copy(
                isVerifying = true,
                errorMessageRes = null,
                infoMessageRes = R.string.sub_msg_verifying,
                showPaymentCancelled = false,
            )
        }

        var unlocked = false
        var sawStatusResponse = false
        var sawNetworkFailure = false
        var sawOtherFailure = false

        repeat(STATUS_POLL_ATTEMPTS) { attempt ->
            if (ignoreVerifyUntilNextCheckout) {
                _uiState.update {
                    it.copy(
                        isVerifying = false,
                        isLoading = false,
                        infoMessageRes = null,
                    )
                }
                return
            }
            val result = repository.getSubscriptionStatus(phone)
            result.onSuccess { data ->
                sawStatusResponse = true
                data.plan_type?.takeIf { it.isNotBlank() }?.let { lastPlanType = it }
                _uiState.update {
                    it.copy(
                        isPremium = data.isPremium,
                        status = data.status,
                    )
                }
                if (data.isPremium) {
                    unlocked = true
                    persistPremiumSession()
                    trackPaymentSuccess(planType = lastPlanType)
                    _uiState.update {
                        it.copy(
                            isVerifying = false,
                            isLoading = false,
                            isCheckoutInProgress = false,
                            showPaymentCancelled = false,
                            premiumUnlocked = showSuccess,
                            // Only after backend confirms Premium (not on Verify alone).
                            infoMessageRes = if (showSuccess) R.string.sub_msg_status_pending else null,
                            errorMessageRes = null,
                        )
                    }
                    return
                }
            }.onFailure { error ->
                if (isNetworkFailure(error)) {
                    sawNetworkFailure = true
                } else {
                    sawOtherFailure = true
                }
            }
            if (attempt < STATUS_POLL_ATTEMPTS - 1) {
                delay(STATUS_POLL_DELAY_MS)
            }
        }

        if (!unlocked) {
            if (!sawStatusResponse && sawNetworkFailure && !sawOtherFailure) {
                _uiState.update {
                    it.copy(
                        isVerifying = false,
                        isLoading = false,
                        errorMessageRes = R.string.sub_msg_network,
                        infoMessageRes = null,
                        showPaymentCancelled = false,
                    )
                }
            } else if (sawStatusResponse) {
                // Cashfree UPI Intent Verify also fires on recon onPending (cancel/reject
                // included). Do not set R.string.sub_msg_status_pending without isPremium confirmation.
                // Confirmed payment still unlocks via isPremium → premiumUnlocked above.
                _uiState.update {
                    it.copy(
                        isVerifying = false,
                        isLoading = false,
                        errorMessageRes = null,
                        infoMessageRes = null,
                        showPaymentCancelled = false,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isVerifying = false,
                        isLoading = false,
                        errorMessageRes = R.string.sub_msg_status_load_fail,
                        infoMessageRes = null,
                        showPaymentCancelled = false,
                    )
                }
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

    private fun trackPaymentInitiated(sessionId: String) {
        if (paymentInitiatedForSessionId == sessionId && awaitingPaymentOutcome) return
        paymentInitiatedForSessionId = sessionId
        awaitingPaymentOutcome = true
        AnalyticsManager.track(
            AnalyticsEvent.PaymentInitiated(planType = lastPlanType.ifBlank { DEFAULT_PLAN_TYPE }),
        )
    }

    private fun trackPaymentSuccess(planType: String) {
        if (!awaitingPaymentOutcome) return
        awaitingPaymentOutcome = false
        AnalyticsManager.track(
            AnalyticsEvent.PaymentSuccess(
                planType = planType.ifBlank { DEFAULT_PLAN_TYPE },
                amount = AUTHORIZATION_AMOUNT,
            ),
        )
    }

    private fun trackPaymentFailed(error: String) {
        if (!awaitingPaymentOutcome) return
        awaitingPaymentOutcome = false
        AnalyticsManager.track(
            AnalyticsEvent.PaymentFailed(
                planType = lastPlanType.ifBlank { DEFAULT_PLAN_TYPE },
                error = error,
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
        private const val STATUS_POLL_ATTEMPTS = 3
        private const val STATUS_POLL_DELAY_MS = 1_000L
        private const val DEFAULT_PLAN_TYPE = "monthly"
        /** ₹3 authorization charge shown on the subscription CTA. */
        private const val AUTHORIZATION_AMOUNT = 3.0

        /**
         * Sticky across ViewModel recreation: after Failure, stay true until user taps Continue/Retry.
         * (Instance default would reset to false and let a late Verify start polling.)
         */
        @Volatile
        private var ignoreVerifyUntilNextCheckout: Boolean = false

        private fun toastForCheckoutFailure(message: String): Int {
            val lower = message.lowercase()
            val isCancel = lower.contains("cancel") ||
                lower.contains("cancelled") ||
                lower.contains("canceled") ||
                lower.contains("user_dropped") ||
                lower.contains("user dropped") ||
                lower.contains("back")
            return if (isCancel) R.string.sub_msg_payment_cancelled else R.string.sub_msg_payment_failed
        }

        private fun isNetworkFailure(error: Throwable): Boolean {
            val msg = error.message.orEmpty()
            return msg.contains("Network error", ignoreCase = true) ||
                msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("failed to connect", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true)
        }

        private fun hinglishFromThrowable(error: Throwable, @StringRes fallback: Int): Int {
            return if (isNetworkFailure(error)) R.string.sub_msg_network else fallback
        }
    }
}
