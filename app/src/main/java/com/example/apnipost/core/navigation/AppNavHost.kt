package com.example.apnipost.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.apnipost.features.auth.presentation.login.LoginScreen
import com.example.apnipost.features.auth.presentation.otp.OtpScreen
import com.example.apnipost.features.home.presentation.HomeScreen
import com.example.apnipost.features.splash.presentation.SplashScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        // TODO: Restore Splash as start destination after backend integration.
        startDestination = Screen.Splash.route,
    ) {
        composable(Screen.Splash.route) {
            SplashScreen(
                onNavigateToLogin = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                },
            )
        }

        composable(Screen.Login.route) {
            LoginScreen(
                phoneNumber = "",
                onPhoneNumberChange = {},
                onContinueClick = {
                    navController.navigate(Screen.Otp.route)
                },
                onLanguageClick = {},
                onTermsClick = {},
                onPrivacyPolicyClick = {},
                onCountryCodeClick = {},
            )
        }

        composable(Screen.Otp.route) {
            // Temporary demo auth: no validation, no Fast2SMS. Entering 6 digits
            // (or tapping verify) navigates directly to Home.
            var otp by rememberSaveable { mutableStateOf("") }
            val goToHome = {
                navController.navigate(Screen.Home.route) {
                    popUpTo(Screen.Login.route) { inclusive = true }
                }
            }
            OtpScreen(
                otp = otp,
                onOtpChange = { value ->
                    otp = value
                    if (value.length == 6) {
                        goToHome()
                    }
                },
                onVerifyClick = goToHome,
                isVerifyEnabled = otp.length == 6,
                onLanguageClick = {},
                onTermsClick = {},
                onPrivacyPolicyClick = {},
            )
        }

        composable(Screen.Home.route) {
            HomeScreen(
                onProfileClick = {},
            )
        }
    }
}
