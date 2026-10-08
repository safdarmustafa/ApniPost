package com.apnipost.app.core.navigation

sealed class Screen(val route: String) {

    data object Splash : Screen("splash")

    data object Login : Screen("login")

    data object Otp : Screen("otp/{phoneNumber}") {
        fun createRoute(phoneNumber: String): String = "otp/$phoneNumber"
    }

    data object ProfileSetup : Screen("profile-setup/{phoneNumber}") {
        fun createRoute(phoneNumber: String): String = "profile-setup/$phoneNumber"
    }

    data object Profile : Screen("profile")

    data object EditProfile : Screen("edit-profile")

    data object About : Screen("about")

    data object Subscription : Screen("subscription")

    data object Home : Screen("home")

    data object Ringtones : Screen("ringtones")
}
