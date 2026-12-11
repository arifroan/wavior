package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.WaviorViewModel
import com.example.data.VideoAspectMode
import com.example.data.formatDuration
import com.example.ui.components.BrightnessVolumeGestureHud
import com.example.ui.components.DoubleTapSeekFeedback
import com.example.ui.components.DoubleTapSeekOverlay
import com.example.ui.components.SeekSide
import com.example.ui.components.VideoGestureHudState
import com.example.ui.components.VideoGestureHudType
import com.example.ui.components.VideoPlayerGestureLayer
import com.example.ui.components.WaviorHairlineDivider
import com.example.ui.components.applyWindowBrightness
import com.example.ui.components.currentWindowBrightnessOrDefault
import com.example.ui.components.readInitialScreenBrightness
import com.example.ui.components.restoreWindowBrightness
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    viewModel: WaviorViewModel,
    onExitPlayer: () -> Unit,
    onSwitchAudioOnly: () -> Unit
) {
    val colors = LocalWaviorColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val playbackState by viewModel.playerManager.playbackState.collectAsStateWithLifecycle()
    val controller by viewModel.playerManager.controllerFlow.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var aspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTracksSheet by remember { mutableStateOf(false) }

    // Gesture HUD & cumulative double-tap seek states
    val originalWindowBrightness = remember(activity) { currentWindowBrightnessOrDefault(activity) }
    var brightnessLevel by remember(context, activity) {
        mutableFloatStateOf(readInitialScreenBrightness(context, activity))
    }
    var gestureHudState by remember { mutableStateOf<VideoGestureHudState?>(null) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    var seekFeedback by remember { mutableStateOf<DoubleTapSeekFeedback?>(null) }
    var seekBurstCounter by remember { mutableIntStateOf(0) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Scrubber drag override
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull() ?: "External Subtitle.srt"
            viewModel.playerManager.attachExternalSubtitle(uri, fileName)
            viewModel.showMessage("Loaded subtitle: $fileName")
        }
    }

    // Edge-to-edge immersive system bar hiding + restore screen brightness on exit
    DisposableEffect(activity, view) {
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            restoreWindowBrightness(activity, originalWindowBrightness)
        }
    }

    // Auto-hide HUD controls after 3.5 seconds while playing
    LaunchedEffect(controlsVisible, playbackState.isPlaying, lastInteractionTime, isLocked) {
        if (controlsVisible && playbackState.isPlaying && !isLocked && !isScrubbing) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Briefly linger Brightness/Volume HUD after finger lift, then fade out cleanly
    LaunchedEffect(isVerticalDragging, gestureHudState != null) {
        if (!isVerticalDragging && gestureHudState != null) {
            delay(450L)
            gestureHudState = null
        }
    }

    // Reset cumulative double-tap seek burst after 900ms of inactivity
    LaunchedEffect(seekFeedback?.burstVersion) {
        if (seekFeedback != null) {
            delay(900L)
            seekFeedback = null
        }
    }

    val resizeModeInt = when (aspectMode) {
        VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        VideoAspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_root")
    ) {
        // Media3 PlayerView Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = resizeModeInt
                    keepScreenOn = true
                    player = controller
                }
            },
            update = { playerView ->
                if (playerView.player !== controller) {
                    playerView.player = controller
                }
                if (playerView.resizeMode != resizeModeInt) {
                    playerView.resizeMode = resizeModeInt
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Gesture Capture Layer (left swipe brightness, right swipe volume, cumulative double-tap seek, single-tap HUD)
        VideoPlayerGestureLayer(
            isLocked = isLocked,
            activeSeekSide = seekFeedback?.side,
            audioManager = audioManager,
            readBrightness = { brightnessLevel },
            onBrightnessUpdate = { nextBrightness ->
                isVerticalDragging = true
                brightnessLevel = nextBrightness
                applyWindowBrightness(activity, nextBrightness)
                gestureHudState = VideoGestureHudState(
                    type = VideoGestureHudType.BRIGHTNESS,
                    percent = (nextBrightness * 100f).roundToInt().coerceIn(0, 100)
                )
            },
            onVolumeUpdate = { nextVolumeFraction ->
                isVerticalDragging = true
                gestureHudState = VideoGestureHudState(
                    type = VideoGestureHudType.VOLUME,
                    percent = (nextVolumeFraction * 100f).roundToInt().coerceIn(0, 100)
                )
            },
            onVerticalDragEnd = {
                isVerticalDragging = false
            },
            onSeekBurst = { side ->
                val stepSec = settings.seekIntervalSeconds.coerceAtLeast(1)
                val deltaMs = if (side == SeekSide.RIGHT) stepSec * 1000L else -stepSec * 1000L
                val durationLimit = playbackState.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                val targetPos = (playbackState.positionMs + deltaMs).coerceIn(0L, durationLimit)
                viewModel.playerManager.seekBy(deltaMs)

                seekBurstCounter += 1
                val previous = seekFeedback
                val accumulated = if (previous != null && previous.side == side) {
                    previous.accumulatedSeconds + stepSec
                } else {
                    stepSec
                }
                seekFeedback = DoubleTapSeekFeedback(
                    side = side,
                    accumulatedSeconds = accumulated,
                    targetPositionMs = targetPos,
                    burstVersion = seekBurstCounter
                )
                lastInteractionTime = System.currentTimeMillis()
            },
            onSingleTap = {
                lastInteractionTime = System.currentTimeMillis()
                controlsVisible = !controlsVisible
            }
        )

        // Buffering Indicator
        if (playbackState.isBuffering) {
            CircularProgressIndicator(
                color = colors.accentCyan,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
            )
        }

        // Double-Tap Left/Right Curved OLED Seek Ripple Overlay
        DoubleTapSeekOverlay(
            feedback = seekFeedback,
            durationMs = playbackState.durationMs,
            modifier = Modifier.fillMaxSize()
        )

        // Center Brightness / Volume Gesture HUD Pill
        BrightnessVolumeGestureHud(
            hudState = gestureHudState,
            modifier = Modifier.align(Alignment.Center)
        )

        // Locked Screen Floating Unlock Button
        AnimatedVisibility(
            visible = isLocked && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .safeDrawingPadding()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xE60A0C12))
                    .border(0.5.dp, colors.accentCyan.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .clickable {
                        isLocked = false
                        lastInteractionTime = System.currentTimeMillis()
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("video_unlock_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.LockOpen, contentDescription = "Unlock screen", tint = colors.accentCyan)
                Text("Unlock", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            }
        }

        // Auto-Hiding Full-Screen HUD Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Gradient Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))
                        )
                        .safeDrawingPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onExitPlayer,
                        modifier = Modifier.testTag("video_player_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Exit video player",
                            tint = Color.White
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playbackState.activeMedia?.title ?: "Video",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        playbackState.activeMedia?.artist?.takeIf { it.isNotBlank() }?.let { sub ->
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xB3F8FAFC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Audio Only (Background Play) Button
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.accentCyan.copy(alpha = 0.20f))
                            .border(0.5.dp, colors.accentCyan.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .clickable(onClick = onSwitchAudioOnly)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("video_audio_only_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = "Audio Only Background Play",
                            tint = colors.accentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Audio Only",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accentCyan
                        )
                    }
                }

                // Center Playback Transport
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    IconButton(
                        onClick = {
                            lastInteractionTime = System.currentTimeMillis()
                            viewModel.playerManager.skipPrevious()
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000))
                            .testTag("video_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            lastInteractionTime = System.currentTimeMillis()
                            viewModel.playerManager.togglePlayPause()
                        },
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(colors.accentCyan)
                            .testTag("video_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            lastInteractionTime = System.currentTimeMillis()
                            viewModel.playerManager.skipNext()
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000))
                            .testTag("video_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Bottom Controls & Scrubber
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000)))
                        )
                        .safeDrawingPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    val displayedPosition = if (isScrubbing) scrubPositionMs else playbackState.positionMs
                    val duration = playbackState.durationMs.coerceAtLeast(1L)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatDuration(displayedPosition),
                            style = WaviorTabularTimerStyle,
                            color = Color.White
                        )
                        Slider(
                            value = (displayedPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubPositionMs = (fraction * duration).toLong()
                                lastInteractionTime = System.currentTimeMillis()
                            },
                            onValueChangeFinished = {
                                viewModel.playerManager.seekTo(scrubPositionMs)
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = colors.accentCyan,
                                activeTrackColor = colors.accentCyan,
                                inactiveTrackColor = Color(0x40FFFFFF)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("video_scrubber")
                        )
                        Text(
                            text = formatDuration(playbackState.durationMs),
                            style = WaviorTabularTimerStyle,
                            color = Color(0xB3F8FAFC)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Bottom Action Strip: Lock, Speed, Aspect Ratio, Audio/Subtitles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VideoControlPill(
                            icon = Icons.Filled.Lock,
                            label = "Lock",
                            testTag = "video_lock_button",
                            onClick = { isLocked = true }
                        )

                        VideoControlPill(
                            icon = Icons.Filled.Speed,
                            label = "${playbackState.playbackSpeed}x",
                            testTag = "video_speed_button",
                            onClick = { showSpeedSheet = true }
                        )

                        VideoControlPill(
                            icon = Icons.Filled.AspectRatio,
                            label = aspectMode.label,
                            testTag = "video_aspect_button",
                            onClick = {
                                aspectMode = when (aspectMode) {
                                    VideoAspectMode.FIT -> VideoAspectMode.FILL
                                    VideoAspectMode.FILL -> VideoAspectMode.STRETCH
                                    VideoAspectMode.STRETCH -> VideoAspectMode.FIT
                                }
                                lastInteractionTime = System.currentTimeMillis()
                            }
                        )

                        VideoControlPill(
                            icon = Icons.Filled.Subtitles,
                            label = "Tracks",
                            testTag = "video_tracks_button",
                            onClick = { showTracksSheet = true }
                        )
                    }
                }
            }
        }
    }

    // Playback Speed Selector Sheet
    if (showSpeedSheet) {
        val speeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            containerColor = colors.frostedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Playback Speed",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    speeds.forEach { speed ->
                        val selected = playbackState.playbackSpeed == speed
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) colors.accentCyan.copy(alpha = 0.2f) else Color(0xFF171C28)
                                )
                                .border(
                                    0.5.dp,
                                    if (selected) colors.accentCyan else colors.hairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    viewModel.playerManager.setPlaybackSpeed(speed)
                                    showSpeedSheet = false
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${speed}x",
                                style = WaviorBadgeMonoStyle,
                                color = if (selected) colors.accentCyan else colors.textPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Audio & Subtitle Track Selector Sheet
    if (showTracksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTracksSheet = false },
            containerColor = colors.frostedSurface
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        text = "Audio & Subtitles",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "AUDIO TRACKS",
                        style = WaviorBadgeMonoStyle,
                        color = colors.accentCyan
                    )
                }

                if (playbackState.audioTracks.isEmpty()) {
                    item {
                        Text(
                            text = "Default audio stream active",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(playbackState.audioTracks, key = { it.id }) { track ->
                        TrackSelectRow(
                            label = track.label,
                            selected = track.isSelected,
                            onClick = { viewModel.playerManager.selectAudioTrack(track) }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(10.dp))
                    WaviorHairlineDivider()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "SUBTITLES",
                        style = WaviorBadgeMonoStyle,
                        color = colors.accentIndigo
                    )
                }

                item {
                    TrackSelectRow(
                        label = "Subtitles Off",
                        selected = playbackState.subtitleTracks.none { it.isSelected },
                        onClick = { viewModel.playerManager.selectSubtitleTrack(null) }
                    )
                }

                items(playbackState.subtitleTracks, key = { it.id }) { sub ->
                    TrackSelectRow(
                        label = sub.label,
                        selected = sub.isSelected,
                        onClick = { viewModel.playerManager.selectSubtitleTrack(sub) }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentCyan.copy(alpha = 0.14f))
                            .border(0.5.dp, colors.accentCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable {
                                showTracksSheet = false
                                subtitlePickerLauncher.launch(arrayOf("*/*"))
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("load_external_subtitle_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            tint = colors.accentCyan
                        )
                        Column {
                            Text(
                                text = "Load External Subtitle (.srt / .ass / .vtt)",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.accentCyan
                            )
                            playbackState.externalSubtitleLabel?.let { activeExt ->
                                Text(
                                    text = "Loaded: $activeExt",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(28.dp))
                }
            }
        }
    }
}

@Composable
private fun VideoControlPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xB3000000))
            .border(0.5.dp, Color(0x26FFFFFF), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = WaviorBadgeMonoStyle,
            color = Color.White
        )
    }
}

@Composable
private fun TrackSelectRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalWaviorColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) colors.accentCyan else colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Selected",
                tint = colors.accentCyan,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
