package com.apnipost.app.features.ringtones.presentation

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.apnipost.app.R
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsManager
import com.apnipost.app.features.home.presentation.AllCategoryName
import com.apnipost.app.features.home.presentation.FeedMediaCache
import com.apnipost.app.features.ringtones.data.local.RingtoneFileStore
import com.apnipost.app.features.ringtones.data.local.RingtonePrefs
import com.apnipost.app.features.ringtones.data.model.Ringtone
import com.apnipost.app.features.ringtones.data.model.RingtoneCategory
import com.apnipost.app.features.ringtones.data.model.RingtoneTarget
import com.apnipost.app.features.ringtones.data.repository.RingtonesRepository
import com.apnipost.app.features.ringtones.data.system.RingtoneSystem
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "ApniPost/Ringtones"
private const val ProgressTickMs = 200L

/** "All" chip. Added by the app, never stored in `ringtone_categories`. Label resolved in UI. */
internal val AllRingtoneCategory = RingtoneCategory(name = AllCategoryName, label = AllCategoryName)

/** State of the single preview player (one ringtone at a time). */
data class PreviewState(
    val ringtone: Ringtone,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Which bottom sheet is open. */
sealed interface RingtoneSheet {
    data class Permission(val ringtone: Ringtone, val target: RingtoneTarget) : RingtoneSheet
    data class Success(
        val ringtone: Ringtone,
        val target: RingtoneTarget,
        val canUndo: Boolean,
    ) : RingtoneSheet
}

/** Long-running action shown as a spinner on its button. */
enum class RingtoneWork { Setting, Sharing, Downloading, Restoring }

data class RingtonesUiState(
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    val ringtones: List<Ringtone> = emptyList(),
    /** [AllRingtoneCategory] first, then non-empty categories in admin `display_order`. */
    val categories: List<RingtoneCategory> = listOf(AllRingtoneCategory),
    val selectedCategory: String = AllCategoryName,
    val preview: PreviewState? = null,
    val sheet: RingtoneSheet? = null,
    val work: RingtoneWork? = null,
    /** Ringtone the current [work] is for, so only its button shows a spinner. */
    val workRingtoneId: String? = null,
    /** Targets each ringtone is currently set for, verified against the system. */
    val appliedTargets: Map<String, Set<RingtoneTarget>> = emptyMap(),
) {
    val visibleRingtones: List<Ringtone>
        get() = if (selectedCategory == AllCategoryName) {
            ringtones
        } else {
            ringtones.filter { it.category == selectedCategory }
        }

    /** Chip label for a ringtone's category, for the row subtitle. */
    fun categoryLabel(name: String): String =
        categories.firstOrNull { it.name == name }?.label ?: name
}

/** One-off effects the screen performs (Activity intents, snackbars, haptics). */
sealed interface RingtonesEffect {
    data class Message(@StringRes val messageRes: Int) : RingtonesEffect
    data object OpenWriteSettings : RingtonesEffect
    data object RequestStoragePermission : RingtonesEffect
    data class Share(val ringtone: Ringtone, val uri: Uri) : RingtonesEffect
    data object SetSucceeded : RingtonesEffect
}

class RingtonesViewModel(
    private val appContext: Context,
    private val repository: RingtonesRepository = RingtonesRepository(),
    private val fileStore: RingtoneFileStore = RingtoneFileStore(appContext),
    private val system: RingtoneSystem = RingtoneSystem(appContext),
    private val prefs: RingtonePrefs = RingtonePrefs(appContext),
) : ViewModel() {

    private val _uiState = MutableStateFlow(RingtonesUiState())
    val uiState: StateFlow<RingtonesUiState> = _uiState.asStateFlow()

    private val _effects = Channel<RingtonesEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var player: ExoPlayer? = null
    private var progressJob: Job? = null

    /** A set waiting for the user to grant a permission and come back. */
    private var pendingSet: Ringtone? = null

    /** An action waiting for the Android 9-and-below storage permission. */
    private var pendingStorageAction: (() -> Unit)? = null

    /** Sound that was set before the last apply, for "put old ringtone back". */
    private var lastPrevious: Triple<RingtoneTarget, Uri?, String>? = null

    init {
        prefs.markRingtonesOpened()
        AnalyticsManager.track(AnalyticsEvent.RingtonesOpened)
        loadRingtones()
    }

    fun loadRingtones() {
        _uiState.update { it.copy(isLoading = true, hasError = false) }
        viewModelScope.launch {
            val categoriesResult = async { repository.fetchCategories() }
            val ringtonesResult = repository.fetchRingtones()
            // Without the categories table the list still works; chips then
            // fall back to the English names found on the ringtones.
            val tableCategories = categoriesResult.await().getOrNull()
            ringtonesResult
                .onSuccess { ringtones ->
                    _uiState.update { state ->
                        val categories = ringtoneChipsOf(tableCategories, ringtones)
                        state.copy(
                            isLoading = false,
                            ringtones = ringtones,
                            categories = categories,
                            // Keep the chip the user picked if it still exists.
                            selectedCategory = categories
                                .firstOrNull { it.name == state.selectedCategory }
                                ?.name
                                ?: AllCategoryName,
                        )
                    }
                    refreshAppliedTargets()
                }
                .onFailure {
                    _uiState.update { it.copy(isLoading = false, hasError = true) }
                }
        }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    // region Preview

    /** Row tap: plays it, or pauses/resumes when it is already the current preview. */
    fun togglePreview(ringtone: Ringtone) {
        val current = _uiState.value.preview
        val player = player ?: createPlayer().also { player = it }
        if (current?.ringtone?.id == ringtone.id) {
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
            return
        }
        player.setMediaItem(MediaItem.fromUri(ringtone.audioUrl))
        player.prepare()
        player.play()
        _uiState.update {
            it.copy(
                preview = PreviewState(
                    ringtone = ringtone,
                    isBuffering = true,
                    durationMs = ringtone.durationSec * 1000L,
                ),
            )
        }
        AnalyticsManager.track(
            AnalyticsEvent.RingtonePreviewed(ringtoneId = ringtone.id, category = ringtone.category),
        )
    }

    /** Called when the screen stops (app in background, screen off). */
    fun pausePreview() {
        player?.pause()
    }

    @OptIn(UnstableApi::class)
    private fun createPlayer(): ExoPlayer =
        ExoPlayer.Builder(appContext)
            // Same on-disk cache as the feed, so a tone is downloaded once.
            .setMediaSourceFactory(FeedMediaCache.mediaSourceFactory(appContext))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply { addListener(playerListener) }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updatePreview { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startProgressTicks() else progressJob?.cancel()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = player ?: return
            updatePreview {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = player.duration.takeIf { d -> d > 0 } ?: it.durationMs,
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                // Back to the start, paused, ready to replay.
                player.pause()
                player.seekTo(0)
                updatePreview { it.copy(positionMs = 0L, isPlaying = false) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "preview error: ${error.errorCodeName}", error)
            updatePreview { it.copy(isPlaying = false, isBuffering = false) }
            sendEffect(RingtonesEffect.Message(R.string.ringtones_play_failed))
        }
    }

    private fun startProgressTicks() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                val position = player?.currentPosition ?: 0L
                updatePreview { it.copy(positionMs = position) }
                delay(ProgressTickMs)
            }
        }
    }

    private fun updatePreview(transform: (PreviewState) -> PreviewState) {
        _uiState.update { state -> state.copy(preview = state.preview?.let(transform)) }
    }

    // endregion

    // region Set flow

    fun dismissSheet() {
        if (_uiState.value.work == RingtoneWork.Setting) return
        pendingSet = null
        _uiState.update { it.copy(sheet = null) }
    }

    /** "सेट करें": sets [ringtone] as the phone's call ringtone in one tap. */
    fun setAsRingtone(ringtone: Ringtone) {
        if (_uiState.value.work != null) return
        val target = RingtoneTarget.CALL
        when {
            !system.canWriteSettings() -> {
                pendingSet = ringtone
                _uiState.update { it.copy(sheet = RingtoneSheet.Permission(ringtone, target)) }
            }
            system.needsLegacyStoragePermission() -> {
                pendingStorageAction = { setAsRingtone(ringtone) }
                sendEffect(RingtonesEffect.RequestStoragePermission)
            }
            else -> applyRingtone(ringtone, target)
        }
    }

    /** "सेटिंग खोलें" on the permission sheet. */
    fun openWriteSettings() {
        sendEffect(RingtonesEffect.OpenWriteSettings)
    }

    /** Screen resumed: finish a set that was waiting for the settings toggle. */
    fun onScreenResumed() {
        refreshAppliedTargets()
        val ringtone = pendingSet ?: return
        if (system.canWriteSettings()) {
            pendingSet = null
            setAsRingtone(ringtone)
        }
    }

    fun onStoragePermissionResult(granted: Boolean) {
        val action = pendingStorageAction
        pendingStorageAction = null
        if (granted) {
            action?.invoke()
        } else {
            sendEffect(RingtonesEffect.Message(R.string.ringtones_storage_denied))
        }
    }

    private fun applyRingtone(ringtone: Ringtone, target: RingtoneTarget) {
        _uiState.update { it.copy(work = RingtoneWork.Setting, workRingtoneId = ringtone.id) }
        viewModelScope.launch {
            runCatching {
                val file = fileStore.getOrDownload(ringtone)
                system.apply(ringtone, file, target)
            }.onSuccess { applied ->
                prefs.saveApplied(target, ringtone.id, applied.uri.toString())
                lastPrevious = Triple(target, applied.previousUri, ringtone.id)
                AnalyticsManager.track(
                    AnalyticsEvent.RingtoneSet(
                        ringtoneId = ringtone.id,
                        category = ringtone.category,
                        target = target.analyticsName,
                    ),
                )
                _uiState.update {
                    it.copy(
                        work = null,
                        workRingtoneId = null,
                        sheet = RingtoneSheet.Success(ringtone, target, canUndo = true),
                    )
                }
                refreshAppliedTargets()
                sendEffect(RingtonesEffect.SetSucceeded)
            }.onFailure { error ->
                Log.e(TAG, "apply failed: ${error.message}", error)
                _uiState.update { it.copy(work = null, workRingtoneId = null) }
                sendEffect(RingtonesEffect.Message(R.string.ringtones_set_failed))
            }
        }
    }

    /** "पुरानी रिंगटोन वापस लगाएं" on the success sheet. */
    fun restorePrevious() {
        val (target, previousUri, ringtoneId) = lastPrevious ?: return
        if (_uiState.value.work != null) return
        _uiState.update { it.copy(work = RingtoneWork.Restoring) }
        viewModelScope.launch {
            runCatching { system.restore(target, previousUri) }
                .onSuccess {
                    if (prefs.applied(target)?.first == ringtoneId) prefs.clearApplied(target)
                    lastPrevious = null
                    AnalyticsManager.track(AnalyticsEvent.RingtoneRestored(target.analyticsName))
                    _uiState.update { it.copy(work = null, workRingtoneId = null, sheet = null) }
                    refreshAppliedTargets()
                    sendEffect(RingtonesEffect.Message(R.string.ringtones_restored))
                }
                .onFailure { error ->
                    Log.e(TAG, "restore failed: ${error.message}", error)
                    _uiState.update { it.copy(work = null, workRingtoneId = null) }
                    sendEffect(RingtonesEffect.Message(R.string.ringtones_set_failed))
                }
        }
    }

    /**
     * Badges come from what ApniPost last applied, but only while the phone's
     * setting still points at it (the user may have changed it elsewhere).
     */
    private fun refreshAppliedTargets() {
        val applied = mutableMapOf<String, MutableSet<RingtoneTarget>>()
        RingtoneTarget.entries.forEach { target ->
            val (id, uri) = prefs.applied(target) ?: return@forEach
            if (system.currentDefault(target)?.toString() == uri) {
                applied.getOrPut(id) { mutableSetOf() } += target
            }
        }
        _uiState.update { it.copy(appliedTargets = applied) }
    }

    // endregion

    // region Share & download

    fun share(ringtone: Ringtone) {
        if (_uiState.value.work != null) return
        _uiState.update { it.copy(work = RingtoneWork.Sharing, workRingtoneId = ringtone.id) }
        viewModelScope.launch {
            runCatching {
                val file = fileStore.getOrDownload(ringtone)
                FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            }.onSuccess { uri ->
                _uiState.update { it.copy(work = null, workRingtoneId = null) }
                sendEffect(RingtonesEffect.Share(ringtone, uri))
            }.onFailure { error ->
                Log.e(TAG, "share failed: ${error.message}", error)
                _uiState.update { it.copy(work = null, workRingtoneId = null) }
                sendEffect(RingtonesEffect.Message(R.string.ringtones_share_failed))
            }
        }
    }

    fun download(ringtone: Ringtone) {
        if (_uiState.value.work != null) return
        if (system.needsLegacyStoragePermission()) {
            pendingStorageAction = { download(ringtone) }
            sendEffect(RingtonesEffect.RequestStoragePermission)
            return
        }
        _uiState.update { it.copy(work = RingtoneWork.Downloading, workRingtoneId = ringtone.id) }
        viewModelScope.launch {
            runCatching {
                val file = fileStore.getOrDownload(ringtone)
                system.saveToMusic(ringtone, file)
            }.onSuccess {
                AnalyticsManager.track(AnalyticsEvent.RingtoneDownloaded(ringtone.id))
                _uiState.update { it.copy(work = null, workRingtoneId = null) }
                sendEffect(RingtonesEffect.Message(R.string.ringtones_download_success))
            }.onFailure { error ->
                Log.e(TAG, "download failed: ${error.message}", error)
                _uiState.update { it.copy(work = null, workRingtoneId = null) }
                sendEffect(RingtonesEffect.Message(R.string.ringtones_download_failed))
            }
        }
    }

    // endregion

    private fun sendEffect(effect: RingtonesEffect) {
        _effects.trySend(effect)
    }

    override fun onCleared() {
        progressJob?.cancel()
        player?.removeListener(playerListener)
        player?.release()
        player = null
    }

    class Factory(
        private val appContext: Context,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(RingtonesViewModel::class.java)) {
                return RingtonesViewModel(appContext = appContext.applicationContext) as T
            }
            throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }
}

/**
 * Chips for the screen: [AllRingtoneCategory] first, then [categories] in the
 * order given (`display_order`), skipping any with no ringtones yet.
 * When [categories] is null (table could not be read), uses the distinct
 * category names on [ringtones] in newest-first order, labelled in English.
 */
internal fun ringtoneChipsOf(
    categories: List<RingtoneCategory>?,
    ringtones: List<Ringtone>,
): List<RingtoneCategory> {
    val used = ringtones.mapTo(mutableSetOf()) { it.category }
    val chips = categories
        ?.filter { it.name in used }
        ?.distinctBy { it.name }
        ?: used.filter { it.isNotBlank() }.map { RingtoneCategory(name = it, label = it) }
    return listOf(AllRingtoneCategory) + chips
}
