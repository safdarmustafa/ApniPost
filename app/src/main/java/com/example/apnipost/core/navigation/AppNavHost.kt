package com.example.apnipost.core.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.apnipost.core.constants.AppUrls
import com.example.apnipost.core.session.datastore.LocalSessionSource
import com.example.apnipost.core.session.manager.SessionManager
import com.example.apnipost.core.session.model.UserSession
import com.example.apnipost.core.session.repository.SessionRepository
import com.example.apnipost.core.web.openWebsiteUrl
import com.example.apnipost.features.about.presentation.AboutScreen
import com.example.apnipost.features.auth.presentation.AuthViewModel
import com.example.apnipost.features.auth.presentation.login.LoginScreen
import com.example.apnipost.features.auth.presentation.otp.OtpScreen
import com.example.apnipost.features.auth.presentation.profile.ProfileSetupScreen
import com.example.apnipost.features.auth.presentation.profile.ProfileSetupViewModel
import com.example.apnipost.features.home.presentation.HomeScreen
import com.example.apnipost.features.home.presentation.HomeViewModel
import com.example.apnipost.features.profile.presentation.EditProfileScreen
import com.example.apnipost.features.profile.presentation.EditProfileViewModel
import com.example.apnipost.features.profile.presentation.ProfileScreen
import com.example.apnipost.features.splash.presentation.SplashScreen
import kotlinx.coroutines.launch

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val appContext = LocalContext.current.applicationContext
    val context = LocalContext.current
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
                onNavigateToHome = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                },
            )
        }

        composable(Screen.Login.route) {
            val viewModel: AuthViewModel = viewModel()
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
                onLanguageClick = {},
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
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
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
                onLanguageClick = {},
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
                ),
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isSuccess) {
                if (uiState.isSuccess) {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.ProfileSetup.route) { inclusive = true }
                    }
                    viewModel.consumeSuccess()
                }
            }

            val galleryPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia(),
            ) { uri ->
                viewModel.onPhotoSelected(uri)
            }

            ProfileSetupScreen(
                name = uiState.name,
                photoUri = uiState.photoUri,
                isContinueEnabled = uiState.isContinueEnabled,
                showNameError = uiState.showNameError,
                isLoading = uiState.isLoading,
                errorMessage = uiState.errorMessage.ifBlank { null },
                onNameChange = viewModel::onNameChange,
                onChoosePhotoClick = {
                    galleryPickerLauncher.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
                onContinueClick = viewModel::onContinue,
            )
        }

        composable(Screen.Home.route) {
            val session by rememberSessionState(sessionManager)
            val sessionPhotoUri = remember(session?.profilePhoto, session?.lastSyncedAt) {
                session.toDisplayProfilePhotoUri()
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

            HomeScreen(
                sessionDisplayName = session?.name.orEmpty(),
                sessionProfilePhotoUri = sessionPhotoUri,
                onProfileClick = {
                    navController.navigate(Screen.Profile.route)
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
                postsError = homeUiState.postsError,
                onPostsErrorConsumed = homeViewModel::consumePostsError,
            )
        }

        composable(Screen.Profile.route) {
            val scope = rememberCoroutineScope()
            val session by rememberSessionState(sessionManager)
            val sessionPhotoUri = remember(session?.profilePhoto, session?.lastSyncedAt) {
                session.toDisplayProfilePhotoUri()
            }

            ProfileScreen(
                name = session?.name.orEmpty(),
                phone = session?.phone.orEmpty(),
                profilePhotoUri = sessionPhotoUri,
                onEditProfileClick = {
                    navController.navigate(Screen.EditProfile.route)
                },
                onAboutAppClick = {
                    navController.navigate(Screen.About.route)
                },
                onPrivacyPolicyClick = { openWebsiteUrl(context, AppUrls.PRIVACY) },
                onTermsClick = { openWebsiteUrl(context, AppUrls.TERMS) },
                onRefundClick = { openWebsiteUrl(context, AppUrls.REFUND_POLICY) },
                onSupportClick = { openWebsiteUrl(context, AppUrls.SUPPORT) },
                onLogoutClick = {
                    scope.launch {
                        sessionManager.logout()
                        navController.navigate(Screen.Login.route) {
                            popUpTo(navController.graph.id) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                },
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
