package com.apnipost.app.features.home.presentation

import android.os.Build
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import com.apnipost.app.R
import com.apnipost.app.features.home.data.model.MediaType
import kotlin.math.max
import kotlin.math.min

/** Minimum on-screen fraction before a video is treated as the active feed item. */
private const val ActiveVisibilityFraction = 0.5f

/**
 * Start network buffering slightly before autoplay threshold so the first visible
 * (and upcoming) video reaches playable buffer sooner.
 */
private const val PrebufferVisibilityFraction = 0.08f

/** Start playback after this much media is buffered (default ExoPlayer is 2500ms). */
private const val BufferForPlaybackMs = 400

private const val BufferForPlaybackAfterRebufferMs = 800

private const val MinBufferMs = 5_000

private const val MaxBufferMs = 15_000

/**
 * Hard cap on buffered bytes per player. Feed videos can be 1080p60 at ~38 Mbps,
 * where 15s of buffer is ~70MB; with prev/current/next players alive that alone
 * exhausted the heap. 16MB is still the full 15s for typical (~5 Mbps) videos.
 */
private const val TargetBufferBytes = 16 * 1024 * 1024

/**
 * Ensures only one Home-feed video plays at a time.
 */
internal object FeedVideoPlaybackCoordinator {
    private val lock = Any()
    private var activePlayer: ExoPlayer? = null

    fun requestPlay(player: ExoPlayer) {
        synchronized(lock) {
            val previous = activePlayer
            if (previous != null && previous !== player) {
                previous.pause()
            }
            activePlayer = player
            player.play()
        }
    }

    fun notifyPaused(player: ExoPlayer) {
        synchronized(lock) {
            if (activePlayer === player) {
                activePlayer = null
            }
        }
    }

    fun clearIfOwner(player: ExoPlayer) {
        notifyPaused(player)
    }
}

/**
 * Crafto-style looping MP4 for Home feed video posts.
 * Autoplays when it is the active visible item (audio on, device volume).
 * No playback controls. Single active player. Pauses off-screen and on background.
 * Video always fills the fixed media container (center-crop / clip); never drives card height.
 */
@Composable
fun FeedVideoPlayer(
    mediaUrl: String,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isInViewport by remember { mutableStateOf(false) }
    var shouldPrebuffer by remember { mutableStateOf(true) }
    var hasBeenOnScreen by remember { mutableStateOf(false) }
    var isLifecycleStarted by remember {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
        )
    }

    val exoPlayer = remember(mediaUrl) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                MinBufferMs,
                MaxBufferMs,
                BufferForPlaybackMs,
                BufferForPlaybackAfterRebufferMs,
            )
            .setTargetBufferBytes(TargetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(loadControl)
            // Shared with branded export so the video is only downloaded once.
            .setMediaSourceFactory(FeedMediaCache.mediaSourceFactory(context))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(mediaUrl))
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = false
                prepare()
            }
    }

    // Keep preparing/buffering when nearly on-screen; autoplay only when this is
    // the settled feed page and it is actually on screen.
    LaunchedEffect(shouldPrebuffer, isInViewport, isActive, isLifecycleStarted, exoPlayer) {
        when {
            isActive && isInViewport && isLifecycleStarted -> {
                hasBeenOnScreen = true
                if (exoPlayer.playbackState == Player.STATE_IDLE) {
                    exoPlayer.prepare()
                }
                FeedVideoPlaybackCoordinator.requestPlay(exoPlayer)
            }
            shouldPrebuffer && isLifecycleStarted -> {
                if (exoPlayer.isPlaying) {
                    exoPlayer.pause()
                }
                FeedVideoPlaybackCoordinator.notifyPaused(exoPlayer)
                if (exoPlayer.playbackState == Player.STATE_IDLE) {
                    exoPlayer.prepare()
                }
            }
            else -> {
                if (exoPlayer.isPlaying) {
                    exoPlayer.pause()
                }
                FeedVideoPlaybackCoordinator.notifyPaused(exoPlayer)
                // A video the user already scrolled past: free its decoder now,
                // on the playback thread. Otherwise release() on disposal blocks
                // the main thread ~100-150ms mid-swipe while the codec shuts
                // down. Scrolling back re-prepares from the disk cache. Upcoming
                // (never shown) pages keep their prebuffer for instant start.
                if (hasBeenOnScreen && isLifecycleStarted &&
                    exoPlayer.playbackState != Player.STATE_IDLE
                ) {
                    exoPlayer.stop()
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isLifecycleStarted = true
                }
                Lifecycle.Event.ON_STOP -> {
                    isLifecycleStarted = false
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                    }
                    FeedVideoPlaybackCoordinator.notifyPaused(exoPlayer)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            FeedVideoPlaybackCoordinator.clearIfOwner(exoPlayer)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .background(Color.Black)
            .onGloballyPositioned { coordinates ->
                if (!coordinates.isAttached) {
                    isInViewport = false
                    shouldPrebuffer = false
                    return@onGloballyPositioned
                }
                val bounds = coordinates.boundsInWindow()
                val viewHeight = view.height.toFloat()
                if (bounds.height <= 0f || bounds.width <= 0f || viewHeight <= 0f) {
                    isInViewport = false
                    shouldPrebuffer = false
                    return@onGloballyPositioned
                }
                val visibleHeight =
                    min(bounds.bottom, viewHeight) - max(bounds.top, 0f)
                val fraction = (visibleHeight / bounds.height).coerceIn(0f, 1f)
                isInViewport = fraction >= ActiveVisibilityFraction
                shouldPrebuffer = fraction >= PrebufferVisibilityFraction
            },
    ) {
        AndroidView(
            factory = { viewContext ->
                (
                    LayoutInflater.from(viewContext)
                        .inflate(R.layout.feed_player_view, /* root = */ null, /* attachToRoot = */ false)
                        as PlayerView
                    ).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                    }
            },
            update = { playerView ->
                if (playerView.player !== exoPlayer) {
                    playerView.player = exoPlayer
                }
            },
            onRelease = { playerView ->
                playerView.player = null
            },
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        )
    }
}

/**
 * Animated GIF via Coil’s GIF decoder — same image pipeline, no extra library.
 */
@Composable
fun FeedGifMedia(
    mediaUrl: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    DisposableEffect(imageLoader) {
        onDispose { imageLoader.shutdown() }
    }

    AsyncImage(
        model = mediaUrl,
        imageLoader = imageLoader,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Crop,
    )
}

/**
 * Dynamic media area used inside [PostTemplateCard].
 * Image path keeps the original AsyncImage crop renderer unchanged.
 */
@Composable
fun TemplateMediaRenderer(
    mediaUrl: String,
    mediaType: String,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
) {
    when (mediaType.trim().lowercase()) {
        MediaType.VIDEO -> {
            FeedVideoPlayer(
                mediaUrl = mediaUrl,
                modifier = modifier,
                isActive = isActive,
            )
        }
        MediaType.GIF -> {
            FeedGifMedia(
                mediaUrl = mediaUrl,
                modifier = modifier,
            )
        }
        else -> {
            AsyncImage(
                model = mediaUrl,
                contentDescription = null,
                modifier = modifier,
                contentScale = ContentScale.Crop,
            )
        }
    }
}
