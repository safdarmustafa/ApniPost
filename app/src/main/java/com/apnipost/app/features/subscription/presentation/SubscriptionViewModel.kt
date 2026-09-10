package com.apnipost.app.features.subscription.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsManager
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.core.session.model.SubscriptionStatus
import com.apnipost.app.features.subscription.checkout.SubscriptionCheckoutBridge
import com.apnipost.app.features.subscription.checkout.SubscriptionPaymentDebug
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
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    /** One-shot Hinglish toast after Cashfree Failure/Cancel (Screen shows Toast). */
    val toastMessage: String? = null,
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
        observeBusyFlagChanges()
        refreshStatus(showLoading = true)
        observeCheckoutEvents()
    }

    /** TEMP debug: log every change to CTA busy flags. */
    private fun observeBusyFlagChanges() {
        viewModelScope.launch {
            var prev = _uiState.value
            _uiState.collect { next ->
                if (prev.isLoading != next.isLoading) {
                    SubscriptionPaymentDebug.log(
                        "isLoading ${prev.isLoading} -> ${next.isLoading}",
                    )
                }
                if (prev.isVerifying != next.isVerifying) {
                    SubscriptionPaymentDebug.log(
                        "isVerifying ${prev.isVerifying} -> ${next.isVerifying}",
                    )
                }
                if (prev.isCheckoutInProgress != next.isCheckoutInProgress) {
                    SubscriptionPaymentDebug.log(
                        "isCheckoutInProgress ${prev.isCheckoutInProgress} -> ${next.isCheckoutInProgress}",
                    )
                    if (!prev.isCheckoutInProgress && next.isCheckoutInProgress) {
                        // Next VERIFY/FAILURE callback becomes 00:00 on the timeline.
                        SubscriptionPaymentDebug.armForNextCallback("checkoutInProgress=true")
                    }
                }
                val prevBusy = prev.isLoading || prev.isVerifying || prev.isCheckoutInProgress
                val nextBusy = next.isLoading || next.isVerifying || next.isCheckoutInProgress
                if (prevBusy != nextBusy) {
                    SubscriptionPaymentDebug.log(
                        "VM busyCombo $prevBusy -> $nextBusy " +
                            "(loading=${next.isLoading} verifying=${next.isVerifying} " +
                            "checkout=${next.isCheckoutInProgress})",
                    )
                }
                prev = next
            }
        }
    }

    fun consumeError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeInfo() {
        _uiState.update { it.copy(infoMessage = null) }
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
                errorMessage = MSG_NO_UPI_APP,
                infoMessage = null,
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
                    errorMessage = MSG_SESSION_EXPIRED,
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
                errorMessage = null,
                infoMessage = null,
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
                it.copy(errorMessage = MSG_PHONE_MISSING)
            }
            return
        }
        viewModelScope.launch {
            if (showLoading) {
                _uiState.update {
                    it.copy(isLoading = true, errorMessage = null, infoMessage = null)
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
                            errorMessage = null,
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
                            errorMessage = hinglishFromThrowable(error, MSG_STATUS_LOAD_FAIL),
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
                it.copy(errorMessage = MSG_PHONE_MISSING)
            }
            return
        }
        if (_uiState.value.isCancellingAutoRenewal) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCancellingAutoRenewal = true,
                    errorMessage = null,
                    infoMessage = null,
                )
            }
            try {
                repository.cancelSubscription(phone)
                    .onSuccess {
                        _uiState.update {
                            it.copy(
                                infoMessage = MSG_CANCEL_SUBMITTED,
                                toastMessage = MSG_CANCEL_SUBMITTED,
                                toastNonce = it.toastNonce + 1,
                            )
                        }
                        // Backend + webhook remain source of truth.
                        refreshStatus()
                    }
                    .onFailure { error ->
                        val message = hinglishFromThrowable(error, MSG_CANCEL_FAIL)
                        _uiState.update {
                            it.copy(
                                errorMessage = message,
                                toastMessage = message,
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
                it.copy(errorMessage = MSG_PHONE_MISSING)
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
                    errorMessage = null,
                    infoMessage = null,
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
                            errorMessage = hinglishFromThrowable(error, MSG_CREATE_FAIL),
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
                errorMessage = null,
                infoMessage = null,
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
                    errorMessage = MSG_PHONE_MISSING,
                )
            }
            return
        }
        val state = _uiState.value
        if (state.isLoading || state.isVerifying || state.isCheckoutInProgress) return

        _uiState.update {
            it.copy(
                showPaymentCancelled = false,
                errorMessage = null,
                infoMessage = null,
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
        trackPaymentFailed(message.ifBlank { MSG_CHECKOUT_OPEN_FAIL })
        _uiState.update {
            it.copy(
                isLoading = false,
                isVerifying = false,
                isCheckoutInProgress = false,
                showUpiAppPicker = false,
                upiIntentReady = null,
                showPaymentCancelled = false,
                errorMessage = MSG_CHECKOUT_OPEN_FAIL,
                infoMessage = null,
            )
        }
    }

    /**
     * Only Continue / Retry may clear Failure suppression and arm a new Cashfree launch.
     */
    private fun armCheckoutForUserTap() {
        ignoreVerifyUntilNextCheckout = false
        userCheckoutArmed = true
        SubscriptionPaymentDebug.log("armCheckoutForUserTap ignore=false armed=true")
    }

    /**
     * Re-opens the UPI app picker for [lastCheckoutSession] (no new create-subscription).
     * @return true if a cached session was shown.
     */
    private fun relaunchCachedCheckout(): Boolean {
        val cached = lastCheckoutSession ?: return false
        if (!userCheckoutArmed) {
            SubscriptionPaymentDebug.log("relaunchCachedCheckout BLOCKED (not user-armed)")
            return false
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                isVerifying = false,
                isCheckoutInProgress = false,
                showPaymentCancelled = false,
                errorMessage = null,
                infoMessage = null,
                upiIntentReady = null,
                showUpiAppPicker = true,
            )
        }
        return true
    }

    private suspend fun handleCreateSubscriptionResult(data: CreateSubscriptionData) {
        // Late create after Failure/Cancel must not re-arm checkout or clear ignore.
        if (!userCheckoutArmed || ignoreVerifyUntilNextCheckout) {
            SubscriptionPaymentDebug.log(
                "handleCreateSubscriptionResult DISCARDED " +
                    "armed=$userCheckoutArmed ignore=$ignoreVerifyUntilNextCheckout",
            )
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
                            errorMessage = null,
                            infoMessage = null,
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
                            errorMessage = MSG_SESSION_EXPIRED,
                            infoMessage = null,
                        )
                    }
                }
                else -> {
                    userCheckoutArmed = false
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            infoMessage = MSG_ALREADY_EXISTS,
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
                    errorMessage = MSG_SESSION_INCOMPLETE,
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
                errorMessage = null,
                infoMessage = null,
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
                        SubscriptionPaymentDebug.log(
                            "VM Event.Verify ignore=$ignoreVerifyUntilNextCheckout",
                        )
                        // Stale Verify after Failure/Cancel must not re-lock Continue (~12s poll).
                        if (ignoreVerifyUntilNextCheckout) {
                            SubscriptionPaymentDebug.log("VM Event.Verify IGNORED")
                            return@collect
                        }
                        premiumVerifyJob?.cancel()
                        premiumVerifyJob = viewModelScope.launch {
                            // Re-check: Failure may have won the race after this job was scheduled.
                            if (ignoreVerifyUntilNextCheckout) {
                                SubscriptionPaymentDebug.log(
                                    "VM Verify launch aborted (ignore set before isVerifying)",
                                )
                                return@launch
                            }
                            _uiState.update {
                                it.copy(
                                    isCheckoutInProgress = false,
                                    isVerifying = true,
                                    infoMessage = MSG_VERIFYING,
                                    errorMessage = null,
                                    showPaymentCancelled = false,
                                )
                            }
                            verifyPremiumFromBackend(showSuccess = true)
                        }
                    }
                    is SubscriptionCheckoutBridge.Event.Failure -> {
                        SubscriptionPaymentDebug.log(
                            "VM Event.Failure message=${event.message}",
                        )
                        // Stop ALL CTA loading. Stay idle until user taps Continue again.
                        ignoreVerifyUntilNextCheckout = true
                        userCheckoutArmed = false
                        createSubscriptionJob?.cancel()
                        createSubscriptionJob = null
                        premiumVerifyJob?.cancel()
                        premiumVerifyJob = null
                        val toast = toastForCheckoutFailure(event.message)
                        trackPaymentFailed(toast)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isVerifying = false,
                                isCheckoutInProgress = false,
                                showUpiAppPicker = false,
                                upiIntentReady = null,
                                showPaymentCancelled = false,
                                errorMessage = null,
                                infoMessage = null,
                                toastMessage = toast,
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
        SubscriptionPaymentDebug.log(
            "refreshStatusAfterPaymentCancelled ENTER ignore=$ignoreVerifyUntilNextCheckout",
        )
        if (phone.isBlank()) {
            SubscriptionPaymentDebug.log("refreshStatusAfterPaymentCancelled EXIT phoneBlank")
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
                                    errorMessage = null,
                                    infoMessage = null,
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
                                    errorMessage = null,
                                    infoMessage = null,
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
                                errorMessage = null,
                                infoMessage = null,
                            )
                        }
                    }
            } finally {
                SubscriptionPaymentDebug.log("refreshStatusAfterPaymentCancelled EXIT")
            }
        }
    }

    /**
     * Polls subscription-status until Premium is active or attempts are exhausted.
     * Never unlocks Premium from Cashfree SDK callbacks alone.
     */
    private suspend fun verifyPremiumFromBackend(showSuccess: Boolean) {
        SubscriptionPaymentDebug.log(
            "verifyPremiumFromBackend ENTER showSuccess=$showSuccess " +
                "ignore=$ignoreVerifyUntilNextCheckout",
        )
        var exitReason = "completed"
        try {
            _uiState.update {
                it.copy(
                    isVerifying = true,
                    errorMessage = null,
                    infoMessage = MSG_VERIFYING,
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
                            infoMessage = null,
                        )
                    }
                    exitReason = "ignoreVerifyUntilNextCheckout attempt=$attempt"
                    return
                }
                SubscriptionPaymentDebug.log(
                    "verifyPremiumFromBackend poll attempt=${attempt + 1}/$STATUS_POLL_ATTEMPTS",
                )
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
                                infoMessage = if (showSuccess) MSG_STATUS_PENDING else null,
                                errorMessage = null,
                            )
                        }
                        exitReason = "unlocked"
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
                            errorMessage = MSG_NETWORK,
                            infoMessage = null,
                            showPaymentCancelled = false,
                        )
                    }
                    exitReason = "networkFail"
                } else if (sawStatusResponse) {
                    // Cashfree UPI Intent Verify also fires on recon onPending (cancel/reject
                    // included). Do not set MSG_STATUS_PENDING without isPremium confirmation.
                    // Confirmed payment still unlocks via isPremium → premiumUnlocked above.
                    _uiState.update {
                        it.copy(
                            isVerifying = false,
                            isLoading = false,
                            errorMessage = null,
                            infoMessage = null,
                            showPaymentCancelled = false,
                        )
                    }
                    exitReason = if (ignoreVerifyUntilNextCheckout) {
                        "ignoreVerifyUntilNextCheckout pendingExhausted"
                    } else {
                        "pendingExhausted"
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isVerifying = false,
                            isLoading = false,
                            errorMessage = MSG_STATUS_LOAD_FAIL,
                            infoMessage = null,
                            showPaymentCancelled = false,
                        )
                    }
                    exitReason = "statusLoadFail"
                }
            }
        } finally {
            SubscriptionPaymentDebug.log("verifyPremiumFromBackend EXIT reason=$exitReason")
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

        private const val MSG_NETWORK = "Internet connect nahi hai."
        private const val MSG_VERIFYING = "Payment verify ho raha hai."
        private const val MSG_CHECKOUT_OPEN_FAIL = "Payment screen open nahi ho saki."
        private const val MSG_NO_UPI_APP =
            "UPI app nahi mila. PhonePe / Google Pay / Paytm install karke try karein."
        /** Shown only after subscription-status confirms isPremium (never on Verify alone). */
        private const val MSG_STATUS_PENDING = "Payment mil gaya. Premium jaldi active ho jayega."
        private const val MSG_PHONE_MISSING = "Phone number nahi mila. Phir se login karein."
        private const val MSG_CREATE_FAIL = "Subscription start nahi ho saki. Phir try karein."
        private const val MSG_SESSION_INCOMPLETE = "Checkout session incomplete hai. Phir try karein."
        private const val MSG_SESSION_EXPIRED = "Payment session expire ho gaya. Phir try karein."
        private const val MSG_ALREADY_EXISTS = "Is account pe subscription pehle se hai."
        private const val MSG_STATUS_LOAD_FAIL = "Status load nahi ho saka. Phir try karein."
        private const val MSG_PAYMENT_CANCELLED = "Payment cancel ho gaya."
        private const val MSG_PAYMENT_FAILED = "Payment complete nahi ho paya. Dobara try karein."
        private const val MSG_CANCEL_SUBMITTED = "Cancellation request submitted."
        private const val MSG_CANCEL_FAIL = "Auto renewal cancel nahi ho saki. Phir try karein."

        private fun toastForCheckoutFailure(message: String): String {
            val lower = message.lowercase()
            val isCancel = lower.contains("cancel") ||
                lower.contains("cancelled") ||
                lower.contains("canceled") ||
                lower.contains("user_dropped") ||
                lower.contains("user dropped") ||
                lower.contains("back")
            return if (isCancel) MSG_PAYMENT_CANCELLED else MSG_PAYMENT_FAILED
        }

        private fun isNetworkFailure(error: Throwable): Boolean {
            val msg = error.message.orEmpty()
            return msg.contains("Network error", ignoreCase = true) ||
                msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("failed to connect", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true)
        }

        private fun hinglishFromThrowable(error: Throwable, fallback: String): String {
            return if (isNetworkFailure(error)) MSG_NETWORK else fallback
        }
    }
}
