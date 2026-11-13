package com.apnipost.app.core.navigation

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.apnipost.app.core.constants.AppUrls
import com.apnipost.app.core.session.datastore.LocalSessionSource
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.core.session.model.UserSession
import com.apnipost.app.core.session.repository.SessionRepository
import com.apnipost.app.core.web.openWebsiteUrl
import com.apnipost.app.features.about.presentation.AboutScreen
import com.apnipost.app.features.auth.presentation.AuthViewModel
import com.apnipost.app.features.auth.presentation.login.LoginScreen
import com.apnipost.app.features.auth.presentation.otp.OtpScreen
import com.apnipost.app.features.auth.presentation.profile.ProfileSetupScreen
import com.apnipost.app.features.auth.presentation.profile.ProfileSetupViewModel
import com.apnipost.app.features.home.presentation.HomeScreen
import com.apnipost.app.features.home.presentation.HomeViewModel
import com.apnipost.app.features.profile.presentation.EditProfileScreen
import com.apnipost.app.features.profile.presentation.EditProfileViewModel
import com.apnipost.app.features.profile.presentation.MembershipUiState
import com.apnipost.app.features.profile.presentation.ProfileScreen
import com.apnipost.app.features.ringtones.data.local.RingtonePrefs
import com.apnipost.app.features.ringtones.presentation.RingtonesRoute
import com.apnipost.app.features.ringtones.presentation.RingtonesViewModel
import com.apnipost.app.features.splash.presentation.SplashScreen
import com.apnipost.app.features.subscription.PremiumAccessResolver
import com.apnipost.app.features.subscription.checkout.CashfreeSubscriptionCheckout
import com.apnipost.app.features.subscription.presentation.SubscriptionScreen
import com.apnipost.app.features.subscription.presentation.SubscriptionViewModel
import kotlinx.coroutines.launch

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val appContext = LocalContext.current.applicationContext
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember(appContext) {
        SessionManager(
            sessionRepository = SessionRepository(
                localSessionSource = LocalSessionSource(context = appContext),
            ),
        )
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route,
    ) {
        composable(Screen.Splash.route) {
            SplashScreen(
                hasValidSession = {
                    sessionManager.currentSession() != null
                },
                onNavigateToLogin = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                },
                checkPremium = {
                    PremiumAccessResolver.isPremiumActive(sessionManager)
                },
                onNavigateAfterStartup = { isPremium ->
                    navigateForPremium(
                        navController = navController,
                        isPremium = isPremium,
                        popUpToRoute = Screen.Splash.route,
                    )
                },
            )
        }

        composable(Screen.Login.route) {
            val viewModel: AuthViewModel = viewModel(
                factory = AuthViewModel.Factory(appContext = appContext),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LoginScreen(
                phoneNumber = uiState.phoneNumber,
                onPhoneNumberChange = viewModel::onPhoneNumberChange,
                onContinueClick = {
                    if (uiState.isPhoneValid) {
                        navController.navigate(Screen.Otp.createRoute(uiState.normalizedPhone))
                    }
                },
                isContinueEnabled = uiState.isPhoneValid && !uiState.isLoading,
                isLoading = uiState.isLoading,
                errorMessage = uiState.errorMessage.ifBlank { null },
                onTermsClick = { openWebsiteUrl(context, AppUrls.TERMS) },
                onPrivacyPolicyClick = { openWebsiteUrl(context, AppUrls.PRIVACY) },
                onCountryCodeClick = {},
            )
        }

        composable(
            route = Screen.Otp.route,
            arguments = listOf(
                navArgument("phoneNumber") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val phoneNumber = backStackEntry.arguments?.getString("phoneNumber").orEmpty()
            val viewModel: AuthViewModel = viewModel(
                factory = AuthViewModel.Factory(
                    appContext = appContext,
                    initialPhone = phoneNumber,
                    startResendTimer = true,
                    sessionManager = sessionManager,
                ),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(
                uiState.navigateToHome,
                uiState.navigateToProfileSetup,
                uiState.normalizedPhone,
            ) {
                when {
                    uiState.navigateToHome -> {
                        // Premium was already checked in verifyOtp, under the loader.
                        navigateForPremium(
                            navController = navController,
                            isPremium = uiState.isPremium,
                            popUpToRoute = Screen.Login.route,
                        )
                        viewModel.consumeNavigation()
                    }
                    uiState.navigateToProfileSetup && uiState.normalizedPhone.isNotBlank() -> {
                        navController.navigate(
                            Screen.ProfileSetup.createRoute(uiState.normalizedPhone),
                        ) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                        viewModel.consumeNavigation()
                    }
                }
            }

            OtpScreen(
                otp = uiState.otp,
                onOtpChange = viewModel::onOtpChange,
                onVerifyClick = viewModel::verifyOtp,
                isVerifyEnabled = uiState.isOtpComplete && !uiState.isLoading,
                isLoading = uiState.isLoading,
                errorMessage = uiState.errorMessage.ifBlank { null },
                resendSecondsRemaining = uiState.resendSecondsRemaining,
                onResendClick = viewModel::resendOtp,
                onTermsClick = { openWebsiteUrl(context, AppUrls.TERMS) },
                onPrivacyPolicyClick = { openWebsiteUrl(context, AppUrls.PRIVACY) },
            )
        }

        composable(
            route = Screen.ProfileSetup.route,
            arguments = listOf(
                navArgument("phoneNumber") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            val phoneNumber = backStackEntry.arguments?.getString("phoneNumber").orEmpty()
            val viewModel: ProfileSetupViewModel = viewModel(
                factory = ProfileSetupViewModel.Factory(
                    phoneNumber = phoneNumber,
                    sessionManager = sessionManager,
                    appContext = appContext,
                ),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isSuccess) {
                if (uiState.isSuccess) {
                    navigateAfterPremiumCheck(
                        navController = navController,
                        sessionManager = sessionManager,
                        popUpToRoute = Screen.ProfileSetup.route,
                    )
                    viewModel.consumeSuccess()
                }
            }

            ProfileSetupScreen(
                name = uiState.name,
                photoUri = uiState.photoUri,
                isContinueEnabled = uiState.isContinueEnabled,
                showNameError = uiState.showNameError,
                isLoading = uiState.isLoading,
                errorMessage = uiState.errorMessage.ifBlank { null },
                onNameChange = viewModel::onNameChange,
                onPhotoSelected = viewModel::onPhotoSelected,
                onContinueClick = viewModel::onContinue,
            )
        }

        composable(Screen.Home.route) {
            val session by rememberSessionState(sessionManager)
            val sessionPhotoUri = remember(session?.profilePhoto, session?.lastSyncedAt) {
                session.toDisplayProfilePhotoUri()
            }

            // Hard gate: Home is unreachable without backend ACTIVE premium.
            LaunchedEffect(session?.id, session?.phone) {
                val phone = session?.phone?.trim().orEmpty()
                if (phone.isEmpty()) {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                    return@LaunchedEffect
                }
                val premium = PremiumAccessResolver.isPremiumActive(sessionManager)
                if (!premium) {
                    navController.navigate(Screen.Subscription.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }

            val homeViewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.Factory(
                    appContext = appContext,
                    sessionManager = sessionManager,
                ),
            )
            val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()
            val filteredPosts by homeViewModel.filteredPosts.collectAsStateWithLifecycle()
            val selectedCategory by homeViewModel.selectedCategory.collectAsStateWithLifecycle()

            // Read again each time Home is shown, so the dot is gone after the first visit.
            val showRingtonesNewBadge = remember { !RingtonePrefs(appContext).hasOpenedRingtones }

            HomeScreen(
                showRingtonesNewBadge = showRingtonesNewBadge,
                sessionDisplayName = session?.name.orEmpty(),
                sessionProfilePhotoUri = sessionPhotoUri,
                onProfileClick = {
                    navController.navigate(Screen.Profile.route)
                },
                onRingtonesClick = {
                    navController.navigate(Screen.Ringtones.route) {
                        launchSingleTop = true
                    }
                },
                isUploadingPhoto = homeUiState.isUploadingPhoto,
                photoUploadError = homeUiState.photoUploadError,
                onPhotoUploadErrorConsumed = homeViewModel::consumePhotoUploadError,
                onProfilePhotoSelected = { uri ->
                    homeViewModel.uploadPhoto(uri)
                },
                isCategoriesLoading = homeUiState.isLoadingCategories,
                categories = homeUiState.categories,
                categoriesError = homeUiState.categoriesError,
                onCategoriesErrorConsumed = homeViewModel::consumeCategoriesError,
                isPostsLoading = homeUiState.isLoadingPosts,
                filteredPosts = filteredPosts,
                selectedCategory = selectedCategory,
                onCategorySelected = homeViewModel::selectCategory,
                onHomeResumed = homeViewModel::onHomeResumed,
                onHomeLeftComposition = homeViewModel::onHomeLeftComposition,
                postsError = homeUiState.postsError,
                onPostsErrorConsumed = homeViewModel::consumePostsError,
            )
        }

        composable(Screen.Profile.route) {
            val profileScope = rememberCoroutineScope()
            val lifecycleOwner = LocalLifecycleOwner.current
            val session by rememberSessionState(sessionManager)
            val sessionPhotoUri = remember(session?.profilePhoto, session?.lastSyncedAt) {
                session.toDisplayProfilePhotoUri()
            }
            var membershipUiState by remember {
                mutableStateOf<MembershipUiState>(MembershipUiState.Loading)
            }

            val subscriptionViewModel: SubscriptionViewModel = viewModel(
                key = "subscription-${session?.id ?: "loading"}",
                factory = SubscriptionViewModel.Factory(
                    phone = session?.phone.orEmpty(),
                    sessionManager = sessionManager,
                ),
            )
            val subscriptionUiState by subscriptionViewModel.uiState.collectAsStateWithLifecycle()

            val onEditProfileClick = remember(navController) {
                { navController.navigate(Screen.EditProfile.route) }
            }
            val onGoPremiumClick = remember(navController) {
                { navController.navigate(Screen.Subscription.route) }
            }
            val onCancelAutoRenewalClick = remember(subscriptionViewModel) {
                { subscriptionViewModel.onCancelAutoRenewal() }
            }
            val onAboutAppClick = remember(navController) {
                { navController.navigate(Screen.About.route) }
            }
            val onShareAppClick = remember(context) {
                {
                    val shareUrl = AppUrls.PLAY_STORE.ifBlank { AppUrls.WEBSITE }
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                    }
                    context.startActivity(
                        Intent.createChooser(sendIntent, null),
                    )
                }
            }
            // Temporary: open website delete-account page until in-app delete exists.
            val onDeleteAccountClick = remember(context) {
                {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse(AppUrls.DELETE_ACCOUNT),
                        ),
                    )
                }
            }
            val onPrivacyPolicyClick = remember(context) {
                { openWebsiteUrl(context, AppUrls.PRIVACY) }
            }
            val onTermsClick = remember(context) {
                { openWebsiteUrl(context, AppUrls.TERMS) }
            }
            val onRefundClick = remember(context) {
                { openWebsiteUrl(context, AppUrls.REFUND_POLICY) }
            }
            val onSupportClick = remember(context) {
                { openWebsiteUrl(context, AppUrls.SUPPORT) }
            }
            val onLogoutClick = remember(navController, sessionManager, profileScope) {
                {
                    profileScope.launch {
                        sessionManager.logout()
                        navController.navigate(Screen.Login.route) {
                            popUpTo(navController.graph.id) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                    Unit
                }
            }

            LaunchedEffect(lifecycleOwner, session?.phone) {
                val phone = session?.phone?.trim().orEmpty()
                if (phone.isEmpty()) {
                    membershipUiState = MembershipUiState.NonPremium
                    return@LaunchedEffect
                }
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    membershipUiState = MembershipUiState.Loading
                    PremiumAccessResolver.refreshFromBackend(sessionManager)
                        .onSuccess { data ->
                            membershipUiState = if (data.isPremium) {
                                MembershipUiState.Premium(
                                    endDate = data.end_date,
                                    nextBillingDate = data.next_billing_date,
                                    autopayEnabled = data.autopay_enabled,
                                    planType = data.plan_type,
                                )
                            } else {
                                MembershipUiState.NonPremium
                            }
                        }
                        .onFailure {
                            membershipUiState = MembershipUiState.NonPremium
                        }
                }
            }

            // After Cancel Auto Renewal finishes, refresh membership from subscription-status.
            var wasCancellingAutoRenewal by remember { mutableStateOf(false) }
            LaunchedEffect(subscriptionUiState.isCancellingAutoRenewal) {
                if (subscriptionUiState.isCancellingAutoRenewal) {
                    wasCancellingAutoRenewal = true
                } else if (wasCancellingAutoRenewal) {
                    wasCancellingAutoRenewal = false
                    PremiumAccessResolver.refreshFromBackend(sessionManager)
                        .onSuccess { data ->
                            membershipUiState = if (data.isPremium) {
                                MembershipUiState.Premium(
                                    endDate = data.end_date,
                                    nextBillingDate = data.next_billing_date,
                                    autopayEnabled = data.autopay_enabled,
                                    planType = data.plan_type,
                                )
                            } else {
                                MembershipUiState.NonPremium
                            }
                        }
                }
            }

            ProfileScreen(
                name = session?.name.orEmpty(),
                phone = session?.phone.orEmpty(),
                profilePhotoUri = sessionPhotoUri,
                membershipUiState = membershipUiState,
                isCancellingAutoRenewal = subscriptionUiState.isCancellingAutoRenewal,
                cancelToastMessageRes = subscriptionUiState.toastMessageRes,
                cancelToastNonce = subscriptionUiState.toastNonce,
                onEditProfileClick = onEditProfileClick,
                onGoPremiumClick = onGoPremiumClick,
                onCancelAutoRenewalClick = onCancelAutoRenewalClick,
                onShareAppClick = onShareAppClick,
                onAboutAppClick = onAboutAppClick,
                onPrivacyPolicyClick = onPrivacyPolicyClick,
                onTermsClick = onTermsClick,
                onRefundClick = onRefundClick,
                onSupportClick = onSupportClick,
                onLogoutClick = onLogoutClick,
                onDeleteAccountClick = onDeleteAccountClick,
            )
        }

        composable(Screen.Subscription.route) {
            val session by rememberSessionState(sessionManager)
            val activity = LocalContext.current as? Activity
            val subscriptionScope = rememberCoroutineScope()
            val subscriptionViewModel: SubscriptionViewModel = viewModel(
                key = "subscription-${session?.id ?: "loading"}",
                factory = SubscriptionViewModel.Factory(
                    phone = session?.phone.orEmpty(),
                    sessionManager = sessionManager,
                ),
            )
            val uiState by subscriptionViewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.upiIntentReady) {
                val launch = uiState.upiIntentReady ?: return@LaunchedEffect
                subscriptionViewModel.consumeUpiIntentReady()
                val host = activity
                if (host == null) {
                    subscriptionViewModel.onCheckoutLaunchFailed("checkout_open_fail")
                    return@LaunchedEffect
                }
                CashfreeSubscriptionCheckout.launchUpiIntent(
                    activity = host,
                    subscriptionId = launch.subscriptionId,
                    subscriptionSessionId = launch.subscriptionSessionId,
                    upiAppPackageName = launch.upiAppPackageName,
                ).onFailure { error ->
                    subscriptionViewModel.onCheckoutLaunchFailed(
                        error.message ?: "checkout_open_fail",
                    )
                }
            }

            LaunchedEffect(uiState.premiumUnlocked) {
                if (uiState.premiumUnlocked) {
                    subscriptionViewModel.consumePremiumUnlocked()
                    navController.navigate(Screen.Home.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }

            // If already ACTIVE (e.g. returning user), go Home immediately.
            LaunchedEffect(uiState.isPremium) {
                if (uiState.isPremium && !uiState.isLoading && !uiState.isVerifying) {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }

            SubscriptionScreen(
                uiState = uiState,
                onBackClick = {
                    val popped = navController.popBackStack()
                    if (!popped) {
                        subscriptionScope.launch {
                            sessionManager.logout()
                            navController.navigate(Screen.Login.route) {
                                popUpTo(navController.graph.id) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                },
                onContinueClick = subscriptionViewModel::onContinueClick,
                onStatusCheckClick = subscriptionViewModel::onStatusCheckClick,
                onRetryPaymentClick = subscriptionViewModel::onRetryPaymentClick,
                onNotNowClick = subscriptionViewModel::onNotNowClick,
                onUpiAppSelected = subscriptionViewModel::onUpiAppSelected,
                onUpiPickerDismissed = subscriptionViewModel::onUpiPickerDismissed,
                onNoUpiAppsAvailable = subscriptionViewModel::onNoUpiAppsAvailable,
            )
        }

        composable(Screen.Ringtones.route) {
            val ringtonesViewModel: RingtonesViewModel = viewModel(
                factory = RingtonesViewModel.Factory(appContext = appContext),
            )
            RingtonesRoute(
                viewModel = ringtonesViewModel,
                onBackClick = { navController.popBackStack() },
            )
        }

        composable(Screen.About.route) {
            AboutScreen(
                onBackClick = { navController.popBackStack() },
                onVisitWebsiteClick = { openWebsiteUrl(context, AppUrls.WEBSITE) },
            )
        }

        composable(Screen.EditProfile.route) {
            val session by rememberSessionState(sessionManager)
            val initialPhotoUri = remember(session?.profilePhoto, session?.lastSyncedAt) {
                session.toDisplayProfilePhotoUri()
            }
            // Key by user id so the ViewModel is not created once with a null session
            // and then stuck with empty photo/name after session loads.
            val viewModel: EditProfileViewModel = viewModel(
                key = "edit-profile-${session?.id ?: "loading"}",
                factory = EditProfileViewModel.Factory(
                    initialName = session?.name.orEmpty(),
                    initialPhotoUri = initialPhotoUri,
                    appContext = appContext,
                    sessionManager = sessionManager,
                ),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isSuccess) {
                if (uiState.isSuccess) {
                    navController.popBackStack()
                    viewModel.consumeSuccess()
                }
            }

            EditProfileScreen(
                name = uiState.name,
                photoUri = uiState.photoUri,
                isSaveEnabled = uiState.isSaveEnabled,
                showNameError = uiState.showNameError,
                isLoading = uiState.isLoading,
                errorMessage = uiState.errorMessage.ifBlank { null },
                onNameChange = viewModel::onNameChange,
                onPhotoSelected = viewModel::onPhotoSelected,
                onSaveClick = viewModel::onSave,
            )
        }
    }
}

/**
 * Routes to Home only when subscription-status reports Premium; otherwise Subscription.
 */
private suspend fun navigateAfterPremiumCheck(
    navController: NavController,
    sessionManager: SessionManager,
    popUpToRoute: String,
) {
    navigateForPremium(
        navController = navController,
        isPremium = PremiumAccessResolver.isPremiumActive(sessionManager),
        popUpToRoute = popUpToRoute,
    )
}

private fun navigateForPremium(
    navController: NavController,
    isPremium: Boolean,
    popUpToRoute: String,
) {
    val destination = if (isPremium) Screen.Home.route else Screen.Subscription.route
    navController.navigate(destination) {
        popUpTo(popUpToRoute) { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * Session state that starts from the session already resolved during startup, so
 * the first composition renders the real user instead of a synthetic null that
 * corrects itself once DataStore emits.
 *
 * Collection continues from [SessionManager.sessionFlow], so later profile
 * changes still arrive normally.
 */
@Composable
private fun rememberSessionState(sessionManager: SessionManager): State<UserSession?> {
    val sessionFlow = remember(sessionManager) { sessionManager.sessionFlow() }
    val resolvedSession = remember(sessionManager) { sessionManager.currentSessionSnapshot() }
    return sessionFlow.collectAsStateWithLifecycle(initialValue = resolvedSession)
}

/**
 * Builds a display [Uri] from the session profile photo.
 * HTTP(S) URLs get a cache-busting query from [UserSession.lastSyncedAt] so Coil
 * refreshes after R2 overwrites the same object key.
 */
private fun UserSession?.toDisplayProfilePhotoUri(): Uri? {
    val photo = this?.profilePhoto?.takeIf { it.isNotBlank() } ?: return null
    val display = if (photo.startsWith("http", ignoreCase = true)) {
        val separator = if (photo.contains("?")) "&" else "?"
        "$photo${separator}t=$lastSyncedAt"
    } else {
        photo
    }
    return runCatching { Uri.parse(display) }.getOrNull()
}
