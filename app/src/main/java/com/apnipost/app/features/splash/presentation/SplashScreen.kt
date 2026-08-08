package com.apnipost.app.features.splash.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.apnipost.app.core.startup.AppInitializer
import com.apnipost.app.core.startup.StartupResult
import com.apnipost.app.core.theme.ApniPostTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** Minimum time the splash UI stays on screen before navigation continues. */
private const val SplashVisibleMs = 1_500L

/**
 * Splash: window theme shows brand via splash_window_background;
 * this composable runs session check → [AppInitializer.initialize] → navigate
 * only on Success. Caller decides Home vs Subscription after Premium check.
 *
 * Startup/session work may finish earlier, but navigation waits until the splash
 * has been visible for [SplashVisibleMs]. Compose content stays transparent so
 * the theme window background remains visible until navigation.
 */
@Composable
fun SplashScreen(
    onNavigateToLogin: () -> Unit,
    onNavigateAfterStartup: () -> Unit,
    hasValidSession: suspend () -> Boolean,
    modifier: Modifier = Modifier,
) {
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        errorMessage = null

        coroutineScope {
            val holdSplash = async { delay(SplashVisibleMs) }

            val loggedIn = hasValidSession()
            if (!loggedIn) {
                holdSplash.await()
                onNavigateToLogin()
                return@coroutineScope
            }

            when (val result = AppInitializer.initialize()) {
                StartupResult.Success -> {
                    holdSplash.await()
                    onNavigateAfterStartup()
                }
                is StartupResult.Failure -> {
                    holdSplash.await()
                    errorMessage = result.reason.ifBlank {
                        "Could not start the app. Please try again."
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (errorMessage != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White),
            ) {
                Spacer(modifier = Modifier.height(300.dp))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { attempt += 1 }) {
                    Text(text = "Retry")
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SplashScreenPreview() {
    ApniPostTheme {
        SplashScreen(
            onNavigateToLogin = {},
            onNavigateAfterStartup = {},
            hasValidSession = { false },
        )
    }
}
