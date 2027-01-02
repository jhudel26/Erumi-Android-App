package com.erumi.nativeapp.features.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness1
import androidx.compose.material.icons.filled.Brightness5
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.erumi.nativeapp.domain.model.DownloadStatus
import com.erumi.nativeapp.shared.ui.components.RunningSpriteLoader
import com.erumi.nativeapp.ui.theme.ErumiBackground
import com.erumi.nativeapp.ui.theme.ErumiBorder
import com.erumi.nativeapp.ui.theme.ErumiElevatedSurface
import com.erumi.nativeapp.ui.theme.ErumiError
import com.erumi.nativeapp.ui.theme.ErumiPrimary
import com.erumi.nativeapp.ui.theme.ErumiPrimaryText
import com.erumi.nativeapp.ui.theme.ErumiSecondary
import com.erumi.nativeapp.ui.theme.ErumiSecondaryText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
private val ASPECT_MODES = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT,
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    AspectRatioFrameLayout.RESIZE_MODE_FILL
)
private val ASPECT_LABELS = listOf("Fit", "Crop", "Stretch")

private enum class PlayerSheetType {
    NONE, SUBTITLES, SPEED, ASPECT, EPISODES
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    onBackClick: () -> Unit,
    viewModel: PlayerViewModel
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val state by viewModel.uiState.collectAsState()

    var isControlsVisible by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheetType.NONE) }
    var isLifecyclePaused by remember { mutableStateOf(false) }

    LaunchedEffect(state.currentEpisodeNumber) {
        isControlsVisible = false
        activeSheet = PlayerSheetType.NONE
    }

    var isDraggingSlider by remember { mutableStateOf(false) }
    var doubleTapSide by remember { mutableStateOf<String?>(null) }

    var volumeLevel by remember { mutableFloatStateOf(0f) }
    var brightnessLevel by remember { mutableFloatStateOf(0.5f) }
    var showVolumeHud by remember { mutableStateOf(false) }
    var showBrightnessHud by remember { mutableStateOf(false) }

    var aspectModeIndex by remember { mutableIntStateOf(0) }
    var autoPlayCountdown by remember { mutableStateOf<Int?>(null) }

    var isLocked by remember { mutableStateOf(false) }
    var showLockIndicator by remember { mutableStateOf(false) }

    // Block hardware back while locked
    BackHandler(enabled = isLocked || activeSheet != PlayerSheetType.NONE) {
        when {
            activeSheet != PlayerSheetType.NONE -> activeSheet = PlayerSheetType.NONE
            isLocked -> showLockIndicator = true
        }
    }

    // Keep screen awake while anime is playing or buffering
    DisposableEffect(activity, state.isPlaying, state.isBuffering) {
        val window = activity?.window
        if (state.isPlaying || state.isBuffering) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(showLockIndicator) {
        if (showLockIndicator) {
            delay(2000)
            showLockIndicator = false
        }
    }

    val volumeScale by animateFloatAsState(
        targetValue = if (showVolumeHud) 1f else 0f,
        animationSpec = tween(200),
        label = "volumeScale"
    )
    val brightnessScale by animateFloatAsState(
        targetValue = if (showBrightnessHud) 1f else 0f,
        animationSpec = tween(200),
        label = "brightnessScale"
    )

    LaunchedEffect(state.showAutoPlayCountdown) {
        if (state.showAutoPlayCountdown && autoPlayCountdown == null) {
            autoPlayCountdown = 5
        } else if (!state.showAutoPlayCountdown) {
            autoPlayCountdown = null
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    LaunchedEffect(Unit) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        volumeLevel = if (max > 0) cur.toFloat() / max else 0f

        val curBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
        brightnessLevel = if (curBrightness in 0f..1f) {
            curBrightness
        } else {
            runCatching {
                android.provider.Settings.System.getInt(
                    context.contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS
                ) / 255f
            }.getOrDefault(0.5f).coerceIn(0.05f, 1f)
        }
    }

    LaunchedEffect(isControlsVisible, state.isPlaying, isDraggingSlider, activeSheet) {
        if (isControlsVisible && state.isPlaying && !isDraggingSlider && activeSheet == PlayerSheetType.NONE) {
            delay(4000)
            isControlsVisible = false
        }
    }

    val doubleTapAlpha = remember { Animatable(0f) }
    LaunchedEffect(doubleTapSide) {
        if (doubleTapSide != null) {
            doubleTapAlpha.snapTo(1f)
            doubleTapAlpha.animateTo(0f, animationSpec = tween(700))
            doubleTapSide = null
        }
    }

    LaunchedEffect(showVolumeHud) {
        if (showVolumeHud) {
            delay(1500)
            showVolumeHud = false
        }
    }

    LaunchedEffect(showBrightnessHud) {
        if (showBrightnessHud) {
            delay(1500)
            showBrightnessHud = false
        }
    }

    // Auto-play countdown pauses/cancels if backgrounded
    LaunchedEffect(autoPlayCountdown, isLifecyclePaused) {
        val count = autoPlayCountdown ?: return@LaunchedEffect
        if (isLifecyclePaused) return@LaunchedEffect
        if (count > 1) {
            delay(1000)
            autoPlayCountdown = count - 1
        } else {
            delay(1000)
            val sorted = state.episodes.sortedBy { it.episodeNumber }
            val idx = sorted.indexOfFirst { it.episodeNumber == state.currentEpisodeNumber }
            val hasNext = if (idx >= 0) idx < sorted.lastIndex else state.currentEpisodeNumber < state.totalEpisodes
            autoPlayCountdown = null
            if (hasNext) {
                viewModel.playNextEpisode()
            } else {
                viewModel.cancelAutoPlay()
            }
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    val inPip = activity?.isInPictureInPictureMode == true
                    if (!inPip) {
                        isLifecyclePaused = true
                        viewModel.pause()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    isLifecyclePaused = true
                    viewModel.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    isLifecyclePaused = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.pause()
        }
    }

    DisposableEffect(Unit) {
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val window = act.window
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        onDispose {
            activity?.let { act ->
                act.requestedOrientation = originalOrientation
                val window = act.window
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                val lp = act.window.attributes
                lp.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                act.window.attributes = lp
            }
        }
    }

    val subtitleBottomPaddingPx = remember(density) { with(density) { 24.dp.roundToPx() } }

    var isHoldingFastForward by remember { mutableStateOf(false) }
    var speedBeforeHold by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. AndroidX Media3 Video Player Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = viewModel.exoPlayer
                    useController = false
                    artworkDisplayMode = PlayerView.ARTWORK_DISPLAY_MODE_OFF
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setShowSubtitleButton(true)
                    setControllerAutoShow(false)
                    resizeMode = ASPECT_MODES[aspectModeIndex]
                    subtitleView?.apply {
                        setUserDefaultStyle()
                        setUserDefaultTextSize()
                        val captioningManager = ctx.getSystemService(Context.CAPTIONING_SERVICE) as? android.view.accessibility.CaptioningManager
                        if (captioningManager?.isEnabled != true) {
                            setStyle(
                                CaptionStyleCompat(
                                    android.graphics.Color.WHITE,
                                    android.graphics.Color.TRANSPARENT,
                                    android.graphics.Color.TRANSPARENT,
                                    CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                    android.graphics.Color.BLACK,
                                    android.graphics.Typeface.DEFAULT_BOLD
                                )
                            )
                            setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                        }
                        visibility = View.VISIBLE
                        setPadding(0, 0, 0, subtitleBottomPaddingPx)
                    }
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                if (playerView.player !== viewModel.exoPlayer) {
                    playerView.player = viewModel.exoPlayer
                }
                if (playerView.resizeMode != ASPECT_MODES[aspectModeIndex]) {
                    playerView.resizeMode = ASPECT_MODES[aspectModeIndex]
                }
            },
            onRelease = { playerView ->
                playerView.player = null
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked) {
                    detectTapGestures(
                        onPress = {
                            try {
                                awaitRelease()
                            } finally {
                                if (isHoldingFastForward) {
                                    isHoldingFastForward = false
                                    viewModel.setPlaybackSpeed(speedBeforeHold)
                                }
                            }
                        },
                        onLongPress = {
                            if (isLocked || state.error != null || state.isBuffering) return@detectTapGestures
                            speedBeforeHold = state.playbackSpeed
                            isHoldingFastForward = true
                            viewModel.setPlaybackSpeed(2f)
                        },
                        onTap = {
                            if (activeSheet != PlayerSheetType.NONE) {
                                activeSheet = PlayerSheetType.NONE
                            } else if (!isLocked) {
                                isControlsVisible = !isControlsVisible
                            } else {
                                showLockIndicator = true
                            }
                        },
                        onDoubleTap = { offset ->
                            if (isLocked) return@detectTapGestures
                            val viewWidth = size.width.toFloat().coerceAtLeast(1f)
                            when {
                                offset.x < viewWidth / 3f -> {
                                    viewModel.seekBackward()
                                    doubleTapSide = "left"
                                }
                                offset.x > viewWidth * 2f / 3f -> {
                                    viewModel.seekForward()
                                    doubleTapSide = "right"
                                }
                                else -> viewModel.togglePlayPause()
                            }
                        }
                    )
                }
                .pointerInput(isLocked) {
                    if (isLocked) return@pointerInput
                    var dragIsBrightness = true
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            val viewWidth = size.width.toFloat().coerceAtLeast(1f)
                            dragIsBrightness = startOffset.x < viewWidth / 2f
                            // Refresh hardware volume & window brightness at drag start
                            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            volumeLevel = if (max > 0) cur.toFloat() / max else 0f
                            val curB = activity?.window?.attributes?.screenBrightness ?: -1f
                            if (curB in 0f..1f) brightnessLevel = curB
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val viewHeight = size.height.toFloat().coerceAtLeast(1f)
                            val delta = -dragAmount / (viewHeight * 0.7f)
                            if (dragIsBrightness) {
                                val newBrightness = (brightnessLevel + delta).coerceIn(0.01f, 1f)
                                brightnessLevel = newBrightness
                                showBrightnessHud = true
                                activity?.let { act ->
                                    val lp = act.window.attributes
                                    lp.screenBrightness = newBrightness
                                    act.window.attributes = lp
                                }
                            } else {
                                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val newLevel = (volumeLevel + delta).coerceIn(0f, 1f)
                                volumeLevel = newLevel
                                audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    (newLevel * max).roundToInt(),
                                    0
                                )
                                showVolumeHud = true
                            }
                        }
                    )
                }
        )

        // 1b. Hold-for-2x Speed Pill
        AnimatedVisibility(
            visible = isHoldingFastForward,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, ErumiPrimary.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = null,
                    tint = ErumiPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "2x Speed",
                    color = ErumiPrimaryText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        // 2. Buffering Spinner
        if (state.isBuffering && state.error == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                RunningSpriteLoader(
                    size = 84.dp,
                    label = "Summoning your stream..."
                )
            }
        }

        // 3. Error Overlay
        state.error?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = ErumiError,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium.copy(color = ErumiPrimaryText),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { viewModel.retryPlayback() },
                            colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary)
                        ) {
                            Text(text = "Retry", color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = onBackClick) {
                            Text(text = "Go Back", color = ErumiPrimaryText)
                        }
                    }
                }
            }
        }

        // 4. Double-tap Seek Ripple Feedback
        if (doubleTapSide != null) {
            val rippleOffset = when (doubleTapSide) {
                "left" -> -100
                "right" -> 100
                else -> 0
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
                    .graphicsLayer { alpha = doubleTapAlpha.value }
            ) {
                Icon(
                    imageVector = when (doubleTapSide) {
                        "left" -> Icons.Default.Replay10
                        "right" -> Icons.Default.Forward10
                        else -> Icons.Default.PlayArrow
                    },
                    contentDescription = null,
                    tint = ErumiPrimary,
                    modifier = Modifier
                        .size(80.dp)
                        .align(Alignment.Center)
                        .offset(x = rippleOffset.dp)
                )
            }
        }

        // 5. Volume HUD (AnimatedVisibility allows exit animation to play cleanly)
        AnimatedVisibility(
            visible = showVolumeHud,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 32.dp)
        ) {
            PlayerHudPill(
                icon = when {
                    volumeLevel > 0.66f -> Icons.AutoMirrored.Filled.VolumeUp
                    volumeLevel > 0.33f -> Icons.AutoMirrored.Filled.VolumeDown
                    else -> Icons.AutoMirrored.Filled.VolumeOff
                },
                fraction = volumeLevel,
                modifier = Modifier.graphicsLayer {
                    scaleX = volumeScale
                    scaleY = volumeScale
                }
            )
        }

        // 6. Brightness HUD
        AnimatedVisibility(
            visible = showBrightnessHud,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 32.dp)
        ) {
            PlayerHudPill(
                icon = when {
                    brightnessLevel > 0.66f -> Icons.Default.Brightness7
                    brightnessLevel > 0.33f -> Icons.Default.Brightness5
                    else -> Icons.Default.Brightness1
                },
                fraction = brightnessLevel,
                modifier = Modifier.graphicsLayer {
                    scaleX = brightnessScale
                    scaleY = brightnessScale
                }
            )
        }

        // 7. Auto-play Countdown
        if (autoPlayCountdown != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 100.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(ErumiElevatedSurface.copy(alpha = 0.94f))
                    .border(1.dp, ErumiPrimary.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Next episode in", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${autoPlayCountdown}s",
                        color = ErumiPrimary,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Button(
                        onClick = {
                            autoPlayCountdown = null
                            viewModel.playNextEpisode()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ErumiPrimary),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Play Now",
                            color = com.erumi.nativeapp.ui.theme.ErumiOnPrimary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    IconButton(
                        onClick = {
                            autoPlayCountdown = null
                            viewModel.cancelAutoPlay()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
                    }
                }
            }
        }

        // 8. Skip Intro Button (suppressed while locked; clears controls bar when visible)
        if (state.showSkipIntro && !isLocked && !state.isBuffering && state.error == null) {
            val skipBottomPadding = if (isControlsVisible) 108.dp else 32.dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = skipBottomPadding, end = 24.dp)
            ) {
                Button(
                    onClick = { viewModel.skipIntro() },
                    colors = ButtonDefaults.buttonColors(containerColor = ErumiElevatedSurface.copy(alpha = 0.88f)),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(ErumiPrimary, ErumiSecondary)))
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = null,
                        tint = ErumiPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Skip Intro",
                        style = MaterialTheme.typography.bodyMedium.copy(color = ErumiPrimaryText, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        // 9. Cinema Overlay Controls
        AnimatedVisibility(
            visible = isControlsVisible && !isLocked && state.error == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top and Bottom Scrims for legible controls over bright video frames
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent))
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))
                        )
                )

                // Top Bar (responsive weight(1f) title so action icons never clip)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .align(Alignment.TopStart),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ErumiPrimaryText)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    ) {
                        Text(
                            text = state.animeTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = ErumiPrimaryText),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.totalEpisodes > 0) {
                                "Episode ${state.currentEpisodeNumber} / ${state.totalEpisodes}"
                            } else {
                                "Episode ${state.currentEpisodeNumber}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondary)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isLocked = true
                                isControlsVisible = false
                                showLockIndicator = true
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(imageVector = Icons.Default.LockOpen, contentDescription = "Lock Screen", tint = ErumiPrimaryText)
                        }

                        if (state.episodes.isNotEmpty()) {
                            IconButton(
                                onClick = { activeSheet = PlayerSheetType.EPISODES },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(imageVector = Icons.AutoMirrored.Filled.List, contentDescription = "Episodes", tint = ErumiPrimaryText)
                            }
                        }

                        TextButton(
                            onClick = { viewModel.toggleAudio() },
                            colors = ButtonDefaults.textButtonColors(containerColor = ErumiElevatedSurface.copy(alpha = 0.85f))
                        ) {
                            Text(
                                text = state.selectedAudio.uppercase(Locale.US),
                                color = ErumiPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        IconButton(
                            onClick = { activeSheet = PlayerSheetType.SUBTITLES },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Subtitles,
                                contentDescription = "Subtitles",
                                tint = if (state.selectedSubtitleId != "off") ErumiPrimary else ErumiPrimaryText
                            )
                        }

                        TextButton(onClick = { activeSheet = PlayerSheetType.SPEED }) {
                            val speedLabel = if (state.playbackSpeed % 1f == 0f) {
                                "${state.playbackSpeed.toInt()}x"
                            } else {
                                "${state.playbackSpeed}x"
                            }
                            Text(text = speedLabel, color = ErumiPrimaryText, fontWeight = FontWeight.Bold)
                        }

                        TextButton(onClick = { activeSheet = PlayerSheetType.ASPECT }) {
                            Text(text = ASPECT_LABELS[aspectModeIndex], color = ErumiPrimaryText, fontWeight = FontWeight.Bold)
                        }

                        val supportsPip = remember(activity) {
                            activity?.packageManager?.hasSystemFeature(
                                android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE
                            ) == true
                        }
                        if (activity != null && supportsPip) {
                            IconButton(
                                onClick = {
                                    runCatching {
                                        val params = android.app.PictureInPictureParams.Builder()
                                            .setAspectRatio(android.util.Rational(16, 9))
                                            .build()
                                        isControlsVisible = false
                                        activity.enterPictureInPictureMode(params)
                                    }
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureInPictureAlt,
                                    contentDescription = "Picture in Picture",
                                    tint = ErumiPrimaryText
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.downloadCurrentEpisode() },
                            enabled = state.downloadStatus != DownloadStatus.COMPLETED &&
                                state.downloadStatus != DownloadStatus.DOWNLOADING &&
                                state.downloadStatus != DownloadStatus.QUEUED &&
                                state.downloadStatus != DownloadStatus.PENDING,
                            modifier = Modifier.size(44.dp)
                        ) {
                            when (state.downloadStatus) {
                                DownloadStatus.COMPLETED -> {
                                    Icon(imageVector = Icons.Default.CheckCircle, contentDescription = "Downloaded", tint = ErumiPrimary)
                                }
                                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.PENDING -> {
                                    CircularProgressIndicator(color = ErumiPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                }
                                else -> {
                                    Icon(imageVector = Icons.Default.Download, contentDescription = "Download Episode", tint = ErumiPrimaryText)
                                }
                            }
                        }
                    }
                }

                // Center Play / Pause & Seek Controls with subtle radial scrim
                val sortedEps = remember(state.episodes) { state.episodes.sortedBy { it.episodeNumber } }
                val curEpIdx = remember(sortedEps, state.currentEpisodeNumber) {
                    sortedEps.indexOfFirst { it.episodeNumber == state.currentEpisodeNumber }
                }
                val hasPrevEp = if (curEpIdx >= 0) curEpIdx > 0 else state.currentEpisodeNumber > 1
                val hasNextEp = if (curEpIdx >= 0) curEpIdx < sortedEps.lastIndex else state.currentEpisodeNumber < state.totalEpisodes
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(40.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.playPrevEpisode() },
                        enabled = hasPrevEp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous Episode",
                            tint = if (hasPrevEp) ErumiPrimaryText else ErumiSecondaryText.copy(alpha = 0.4f),
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    IconButton(onClick = { viewModel.seekBackward() }, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = Icons.Default.Replay10, contentDescription = "Replay 10s", tint = ErumiPrimaryText, modifier = Modifier.size(36.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(ErumiPrimary)
                            .clickable { viewModel.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = com.erumi.nativeapp.ui.theme.ErumiOnPrimary,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    IconButton(onClick = { viewModel.seekForward() }, modifier = Modifier.size(48.dp)) {
                        Icon(imageVector = Icons.Default.Forward10, contentDescription = "Forward 10s", tint = ErumiPrimaryText, modifier = Modifier.size(36.dp))
                    }

                    IconButton(
                        onClick = { viewModel.playNextEpisode() },
                        enabled = hasNextEp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next Episode",
                            tint = if (hasNextEp) ErumiPrimaryText else ErumiSecondaryText.copy(alpha = 0.4f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Isolated Bottom Timeline Bar (only this recomposes at 5 Hz!)
                PlayerTimelineBar(
                    playbackPositionFlow = viewModel.playbackPositionMs,
                    bufferedPositionFlow = viewModel.bufferedPositionMs,
                    durationMs = state.durationMs,
                    onSeekTo = viewModel::seekTo,
                    onDraggingChange = { isDraggingSlider = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // 10. Sleek Translucent Side-Panel Drawer for Landscape Pickers (Episodes, Subtitles, Speed, Aspect)
        AnimatedVisibility(
            visible = activeSheet != PlayerSheetType.NONE,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(tween(180)),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            PlayerSidePanel(
                activeSheet = activeSheet,
                state = state,
                aspectModeIndex = aspectModeIndex,
                onSelectEpisode = { epNum ->
                    viewModel.playEpisode(epNum)
                    activeSheet = PlayerSheetType.NONE
                },
                onSelectSubtitle = { sub ->
                    viewModel.selectSubtitle(sub)
                    activeSheet = PlayerSheetType.NONE
                },
                onSelectSubtitleOff = {
                    viewModel.selectSubtitle("off")
                    activeSheet = PlayerSheetType.NONE
                },
                onSelectSpeed = { speed ->
                    viewModel.setPlaybackSpeed(speed)
                    activeSheet = PlayerSheetType.NONE
                },
                onSelectAspect = { idx ->
                    aspectModeIndex = idx
                    activeSheet = PlayerSheetType.NONE
                },
                onClose = { activeSheet = PlayerSheetType.NONE }
            )
        }

        // 11. Lock Indicator
        if (isLocked && showLockIndicator) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(24.dp))
                    .background(ErumiElevatedSurface.copy(alpha = 0.9f))
                    .border(1.dp, ErumiPrimary.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .clickable {
                        isLocked = false
                        showLockIndicator = false
                        isControlsVisible = true
                    }
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Default.Lock, contentDescription = "Unlock", tint = ErumiPrimary)
                    Text(
                        text = "Screen Locked • Tap to Unlock",
                        color = ErumiPrimaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTimelineBar(
    playbackPositionFlow: StateFlow<Long>,
    bufferedPositionFlow: StateFlow<Long>,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPositionMs by playbackPositionFlow.collectAsState()
    val bufferedPositionMs by bufferedPositionFlow.collectAsState()
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }

    Column(modifier = modifier) {
        val currentDisplayMs = if (isDragging) dragPosition.toLong() else currentPositionMs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTime(currentDisplayMs),
                style = MaterialTheme.typography.labelSmall.copy(color = ErumiPrimaryText, fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = formatTime(durationMs),
                style = MaterialTheme.typography.labelSmall.copy(color = ErumiSecondaryText)
            )
        }

        val maxDuration = durationMs.toFloat().coerceAtLeast(1f)
        val sliderValue = if (isDragging) {
            dragPosition.coerceIn(0f, maxDuration)
        } else {
            currentPositionMs.toFloat().coerceIn(0f, maxDuration)
        }
        val bufferedFraction = (bufferedPositionMs.toFloat() / maxDuration).coerceIn(0f, 1f)

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart
        ) {
            // Buffered range track underneath the seekbar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ErumiBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufferedFraction)
                        .height(4.dp)
                        .background(ErumiSecondaryText.copy(alpha = 0.45f))
                )
            }
            Slider(
                value = sliderValue,
                onValueChange = {
                    if (!isDragging) {
                        isDragging = true
                        onDraggingChange(true)
                    }
                    dragPosition = it
                },
                onValueChangeFinished = {
                    onSeekTo(dragPosition.toLong())
                    isDragging = false
                    onDraggingChange(false)
                },
                valueRange = 0f..maxDuration,
                colors = SliderDefaults.colors(
                    thumbColor = ErumiPrimary,
                    activeTrackColor = ErumiPrimary,
                    inactiveTrackColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PlayerHudPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    fraction: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.3f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ErumiPrimary)
                )
            }
            Text(
                text = "${(fraction * 100).roundToInt()}%",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun PlayerSidePanel(
    activeSheet: PlayerSheetType,
    state: PlayerUiState,
    aspectModeIndex: Int,
    onSelectEpisode: (Int) -> Unit,
    onSelectSubtitle: (com.erumi.nativeapp.domain.model.SubtitleTrack) -> Unit,
    onSelectSubtitleOff: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspect: (Int) -> Unit,
    onClose: () -> Unit
) {
    val title = when (activeSheet) {
        PlayerSheetType.EPISODES -> "Episodes (${state.episodes.size})"
        PlayerSheetType.SUBTITLES -> "Subtitles"
        PlayerSheetType.SPEED -> "Playback Speed"
        PlayerSheetType.ASPECT -> "Aspect Ratio"
        PlayerSheetType.NONE -> ""
    }

    Column(
        modifier = Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(ErumiElevatedSurface.copy(alpha = 0.96f))
            .border(1.dp, ErumiBorder)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = ErumiPrimaryText)
            )
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = ErumiSecondaryText)
            }
        }
        HorizontalDivider(color = ErumiBorder, modifier = Modifier.padding(vertical = 8.dp))

        when (activeSheet) {
            PlayerSheetType.EPISODES -> {
                val uniqueEps = remember(state.episodes) { state.episodes.distinctBy { it.episodeNumber } }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uniqueEps, key = { it.episodeNumber }) { ep ->
                        val isCurrent = ep.episodeNumber == state.currentEpisodeNumber
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isCurrent) ErumiPrimary.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable { onSelectEpisode(ep.episodeNumber) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Episode ${ep.episodeNumber}",
                                color = if (isCurrent) ErumiPrimary else ErumiPrimaryText,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isCurrent) {
                                Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, tint = ErumiPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            PlayerSheetType.SUBTITLES -> {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SidePanelOptionRow(
                        label = "Off",
                        selected = state.selectedSubtitleId == "off",
                        onClick = onSelectSubtitleOff
                    )
                    if (state.availableSubtitles.isEmpty()) {
                        Text(
                            text = "No subtitle tracks available",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ErumiSecondaryText,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        state.availableSubtitles.forEach { sub ->
                            SidePanelOptionRow(
                                label = sub.label,
                                selected = state.selectedSubtitleId == sub.id,
                                onClick = { onSelectSubtitle(sub) }
                            )
                        }
                    }
                }
            }
            PlayerSheetType.SPEED -> {
                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    speeds.forEach { speed ->
                        SidePanelOptionRow(
                            label = "${speed}x",
                            selected = state.playbackSpeed == speed,
                            onClick = { onSelectSpeed(speed) }
                        )
                    }
                }
            }
            PlayerSheetType.ASPECT -> {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ASPECT_LABELS.forEachIndexed { idx, label ->
                        SidePanelOptionRow(
                            label = label,
                            selected = aspectModeIndex == idx,
                            onClick = { onSelectAspect(idx) }
                        )
                    }
                }
            }
            PlayerSheetType.NONE -> Unit
        }
    }
}

@Composable
private fun SidePanelOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ErumiPrimary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (selected) ErumiPrimary else ErumiPrimaryText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
        if (selected) {
            Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = ErumiPrimary, modifier = Modifier.size(18.dp))
        }
    }
}

fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
