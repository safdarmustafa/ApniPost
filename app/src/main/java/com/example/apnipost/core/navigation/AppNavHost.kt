package com.example.apnipost.core.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.apnipost.core.session.datastore.LocalSessionSource
import com.example.apnipost.core.session.manager.SessionManager
import com.example.apnipost.core.session.repository.SessionRepository
import com.example.apnipost.features.auth.presentation.AuthViewModel
import com.example.apnipost.features.auth.presentation.login.LoginScreen
import com.example.apnipost.features.auth.presentation.otp.OtpScreen
import com.example.apnipost.features.auth.presentation.profile.ProfileSetupScreen
import com.example.apnipost.features.auth.presentation.profile.ProfileSetupViewModel
import com.example.apnipost.features.home.presentation.HomeScreen
import com.example.apnipost.features.splash.presentation.SplashScreen
import kotlinx.coroutines.launch

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val appContext = LocalContext.current.applicationContext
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
                    val restored = sessionManager.currentSession()
                    com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                        "3_SESSION_MANAGER_CURRENT (splash)",
                        restored?.profilePhoto,
                        "id=${restored?.id} name='${restored?.name}' isNull=${restored == null}",
                    )
                    restored != null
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

            LaunchedEffect(uiState.otpSent, uiState.normalizedPhone) {
                if (uiState.otpSent && uiState.normalizedPhone.isNotBlank()) {
                    navController.navigate(Screen.Otp.createRoute(uiState.normalizedPhone))
                    viewModel.consumeOtpSent()
                }
            }

            LoginScreen(
                phoneNumber = uiState.phoneNumber,
                onPhoneNumberChange = viewModel::onPhoneNumberChange,
                onContinueClick = viewModel::sendOtp,
                isContinueEnabled = uiState.isPhoneValid && !uiState.isLoading,
                isLoading = uiState.isLoading,
                errorMessage = uiState.errorMessage.ifBlank { null },
                onLanguageClick = {},
                onTermsClick = {},
                onPrivacyPolicyClick = {},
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
                onTermsClick = {},
                onPrivacyPolicyClick = {},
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
            val scope = rememberCoroutineScope()
            val session by sessionManager.sessionFlow()
                .collectAsStateWithLifecycle(initialValue = null)
            val sessionPhotoUri = remember(session?.profilePhoto) {
                session?.profilePhoto
                    ?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            }

            LaunchedEffect(session, sessionPhotoUri) {
                com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                    "3_SESSION_MANAGER_FLOW (home)",
                    session?.profilePhoto,
                    "id=${session?.id} name='${session?.name}' isNull=${session == null}",
                )
                com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                    "4_HOME_UI_VALUES",
                    session?.profilePhoto,
                    "sessionProfilePhotoUri='$sessionPhotoUri' usingDummy=${sessionPhotoUri == null}",
                )
            }

            HomeScreen(
                sessionDisplayName = session?.name.orEmpty(),
                sessionProfilePhotoUri = sessionPhotoUri,
                onProfileClick = {},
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
    }
}
