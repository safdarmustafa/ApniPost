package com.apnipost.app.features.splash.presentation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import com.apnipost.app.R
import com.apnipost.app.core.startup.AppInitializer
import com.apnipost.app.core.startup.StartupResult
import com.apnipost.app.core.theme.ApniPostTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Minimum time the splash UI stays on screen before navigation continues. */
private const val SplashVisibleMs = 1_500L

/** Drawn sizes; splash_mark.png / splash_wordmark.png are 4x of these. */
private val MarkWidth = 155.dp
private val MarkHeight = 135.dp
private val WordmarkWidth = 165.dp
private val WordmarkHeight = 61.75.dp
private val MarkToWordmarkGap = 18.dp

/** Mark settles from this scale while fading in. */
private const val MarkStartScale = 0.9f
private const val MarkRevealMs = 650

/** Wordmark follows the mark, rising into place. */
private const val WordmarkRevealDelayMs = 250
private const val WordmarkRevealMs = 650
private val WordmarkRiseDistance = 14.dp

/**
 * Splash: the window theme (and the Android 12+ system splash) show plain brand
 * blue instantly; this composable animates the logo mark and wordmark in on
 * top of it — the same on every device — then runs session check →
 * [AppInitializer.initialize] (with the Premium check in parallel) → navigate
 * only on Success. Caller decides Home vs Subscription from the Premium result.
 *
 * Startup/session work may finish earlier, but navigation waits until the splash
 * has been visible for [SplashVisibleMs]. Compose content stays transparent so
 * the theme window background remains visible until navigation.
 */
@Composable
fun SplashScreen(
    onNavigateToLogin: () -> Unit,
    onNavigateAfterStartup: (isPremium: Boolean) -> Unit,
    hasValidSession: suspend () -> Boolean,
    checkPremium: suspend () -> Boolean,
    modifier: Modifier = Modifier,
) {
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val markReveal = remember { Animatable(0f) }
    val wordmarkReveal = remember { Animatable(0f) }
    val context = LocalContext.current

    SplashSystemBars(onBlueBackground = errorMessage == null)

    LaunchedEffect(Unit) {
        launch {
            markReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(MarkRevealMs, easing = FastOutSlowInEasing),
            )
        }
        wordmarkReveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = WordmarkRevealMs,
                delayMillis = WordmarkRevealDelayMs,
                easing = FastOutSlowInEasing,
            ),
        )
    }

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

            // Premium check only needs the session, so run it alongside startup
            // instead of after it; navigation still waits for both.
            val premium = async { checkPremium() }

            when (val result = AppInitializer.initialize()) {
                StartupResult.Success -> {
                    val isPremium = premium.await()
                    holdSplash.await()
                    onNavigateAfterStartup(isPremium)
                }
                is StartupResult.Failure -> {
                    premium.cancel()
                    holdSplash.await()
                    errorMessage = userFacingStartupError(
                        context = context,
                        reason = result.reason,
                        cause = result.cause,
                    )
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val riseDistancePx = with(LocalDensity.current) { WordmarkRiseDistance.toPx() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            Image(
                painter = painterResource(R.drawable.splash_mark),
                contentDescription = stringResource(R.string.splash_logo_content_description),
                modifier = Modifier
                    .size(width = MarkWidth, height = MarkHeight)
                    .graphicsLayer {
                        val progress = markReveal.value
                        alpha = progress
                        val scale = MarkStartScale + (1f - MarkStartScale) * progress
                        scaleX = scale
                        scaleY = scale
                    },
            )
            Spacer(modifier = Modifier.height(MarkToWordmarkGap))
            Image(
                painter = painterResource(R.drawable.splash_wordmark),
                contentDescription = null,
                modifier = Modifier
                    .size(width = WordmarkWidth, height = WordmarkHeight)
                    .graphicsLayer {
                        alpha = wordmarkReveal.value
                        translationY = (1f - wordmarkReveal.value) * riseDistancePx
                    },
            )
        }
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
                    Text(text = stringResource(R.string.splash_retry))
                }
            }
        }
    }
}

/**
 * White status / navigation bar icons while the blue splash shows (dark ones over
 * the white error state), then the app's normal white-UI bars (see MainActivity)
 * once the splash leaves. Also swaps the window background to plain white on
 * leaving, so the blue splash never shows through later screens.
 */
@Composable
private fun SplashSystemBars(onBlueBackground: Boolean) {
    val view = LocalView.current
    val window = remember(view) { view.context.findActivity()?.window } ?: return

    DisposableEffect(window) {
        onDispose { window.setBackgroundDrawable(AndroidColor.WHITE.toDrawable()) }
    }

    DisposableEffect(window, onBlueBackground) {
        if (!onBlueBackground) return@DisposableEffect onDispose { }
        val controller = WindowCompat.getInsetsController(window, view)
        val lightStatusBars = controller.isAppearanceLightStatusBars
        val lightNavigationBars = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        // Before Android 15 the 3-button bar keeps MainActivity's white scrim;
        // clear it so the blue runs edge to edge. (Ignored on 15+.)
        @Suppress("DEPRECATION")
        val navigationBarColor = window.navigationBarColor
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
        }
        onDispose {
            controller.isAppearanceLightStatusBars = lightStatusBars
            controller.isAppearanceLightNavigationBars = lightNavigationBars
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                @Suppress("DEPRECATION")
                window.navigationBarColor = navigationBarColor
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Preview(showBackground = true)
@Composable
private fun SplashScreenPreview() {
    ApniPostTheme {
        SplashScreen(
            onNavigateToLogin = {},
            onNavigateAfterStartup = {},
            hasValidSession = { false },
            checkPremium = { false },
        )
    }
}

/**
 * Maps raw startup/network failures to a short user-facing message.
 * Does not change startup behavior — only Splash copy.
 */
private fun userFacingStartupError(
    context: android.content.Context,
    reason: String,
    cause: Throwable?,
): String {
    if (isOfflineOrNetworkFailure(reason, cause)) {
        return context.getString(R.string.splash_error_offline)
    }
    val trimmed = reason.trim()
    if (trimmed.isEmpty()) {
        return context.getString(R.string.splash_error_generic)
    }
    // Avoid dumping long technical HTTP/URL traces to the user.
    if (trimmed.contains("http", ignoreCase = true) ||
        trimmed.contains("supabase", ignoreCase = true) ||
        trimmed.length > 120
    ) {
        return context.getString(R.string.splash_error_generic)
    }
    return trimmed
}

private fun isOfflineOrNetworkFailure(reason: String, cause: Throwable?): Boolean {
    val parts = buildList {
        add(reason)
        cause?.message?.let { add(it) }
        cause?.cause?.message?.let { add(it) }
        cause?.javaClass?.simpleName?.let { add(it) }
        cause?.cause?.javaClass?.simpleName?.let { add(it) }
    }
    val haystack = parts.joinToString(" ").lowercase()
    return haystack.contains("unable to resolve host") ||
        haystack.contains("no address associated with hostname") ||
        haystack.contains("unknownhost") ||
        haystack.contains("failed to connect") ||
        haystack.contains("network is unreachable") ||
        haystack.contains("network error") ||
        haystack.contains("timeout") ||
        haystack.contains("timed out") ||
        haystack.contains("connection reset") ||
        haystack.contains("connection refused") ||
        haystack.contains("socketexception") ||
        haystack.contains("connectexception") ||
        haystack.contains("unknownhostexception")
}
