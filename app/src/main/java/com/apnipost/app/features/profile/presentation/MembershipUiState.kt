package com.apnipost.app.features.profile.presentation

/**
 * Independent UI state for the Profile membership block.
 * Backend subscription-status is the only source of truth — never seed from local session.
 */
sealed interface MembershipUiState {
    /** Skeleton only — no Premium / Go Premium guess. */
    data object Loading : MembershipUiState

    data class Premium(
        val endDate: String?,
        val nextBillingDate: String?,
        val autopayEnabled: Boolean,
        val planType: String?,
    ) : MembershipUiState

    data object NonPremium : MembershipUiState
}
