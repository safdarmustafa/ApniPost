package com.apnipost.app.features.ringtones.presentation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apnipost.app.R
import com.apnipost.app.core.analytics.AnalyticsConstants
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsManager
import com.apnipost.app.features.ringtones.data.model.Ringtone

private const val WhatsAppPackage = "com.whatsapp"
private const val AudioMimeType = "audio/mpeg"

/**
 * Connects [RingtonesScreen] to [RingtonesViewModel] and performs the Android
 * side effects: the system settings page, share intents, the legacy storage
 * prompt, toasts and the success vibration.
 */
@Composable
fun RingtonesRoute(
    viewModel: RingtonesViewModel,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBackClick)

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onStoragePermissionResult(granted) }

    // Resume: finish a set that waited for the settings switch. Stop: pause the preview.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onScreenResumed()
                Lifecycle.Event.ON_STOP -> viewModel.pausePreview()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is RingtonesEffect.Message ->
                    Toast.makeText(context, effect.messageRes, Toast.LENGTH_SHORT).show()
                RingtonesEffect.OpenWriteSettings -> openWriteSettings(context)
                RingtonesEffect.RequestStoragePermission ->
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                is RingtonesEffect.Share -> shareRingtone(context, effect.ringtone, effect.uri)
                RingtonesEffect.SetSucceeded -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    val actions = remember(viewModel) {
        object : RingtonesActions {
            override fun onBackClick() = currentOnBack()
            override fun onCategorySelected(category: String) = viewModel.selectCategory(category)
            override fun onRetryClick() = viewModel.loadRingtones()
            override fun onRingtoneClick(ringtone: Ringtone) = viewModel.togglePreview(ringtone)
            override fun onSetClick(ringtone: Ringtone) = viewModel.setAsRingtone(ringtone)
            override fun onShareClick(ringtone: Ringtone) = viewModel.share(ringtone)
            override fun onDownloadClick(ringtone: Ringtone) = viewModel.download(ringtone)
            override fun onOpenSettingsClick() = viewModel.openWriteSettings()
            override fun onUndoClick() = viewModel.restorePrevious()
            override fun onDismissSheet() = viewModel.dismissSheet()
        }
    }

    RingtonesScreen(uiState = uiState, actions = actions)
}

/** The "Modify system settings" page for this app; app info as a fallback on odd ROMs. */
private fun openWriteSettings(context: Context) {
    val packageUri = "package:${context.packageName}".toUri()
    val opened = runCatching {
        context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri))
    }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }
    }
}

/** WhatsApp first (like posts); the system share sheet if WhatsApp is missing. */
private fun shareRingtone(context: Context, ringtone: Ringtone, uri: Uri) {
    fun sendIntent() = Intent(Intent.ACTION_SEND).apply {
        type = AudioMimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    val platform = try {
        context.startActivity(sendIntent().setPackage(WhatsAppPackage))
        AnalyticsConstants.Platform.WHATSAPP
    } catch (_: ActivityNotFoundException) {
        runCatching {
            context.startActivity(
                Intent.createChooser(sendIntent(), context.getString(R.string.ringtones_share_chooser)),
            )
        }.fold(
            onSuccess = { AnalyticsConstants.Platform.OTHER },
            onFailure = {
                Toast.makeText(context, context.getString(R.string.ringtones_share_failed), Toast.LENGTH_SHORT).show()
                null
            },
        )
    }
    if (platform != null) {
        AnalyticsManager.track(AnalyticsEvent.RingtoneShared(ringtoneId = ringtone.id, platform = platform))
    }
}
