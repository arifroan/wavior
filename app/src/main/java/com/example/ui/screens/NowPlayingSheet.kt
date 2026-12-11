package com.example.ui.screens

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.R
import com.example.WaviorViewModel
import com.example.data.MediaKind
import com.example.data.formatDuration
import com.example.player.EqualizerUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.WaviorHairlineDivider
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sin

private enum class NowPlayingSubSheet { NONE, EQUALIZER, SLEEP_TIMER, QUEUE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    viewModel: WaviorViewModel,
    onDismiss: () -> Unit
) {
    val colors = LocalWaviorColors.current
    val context = LocalContext.current
    val playbackState by viewModel.playerManager.playbackState.collectAsStateWithLifecycle()
    val active = playbackState.activeMedia ?: return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeSubSheet by remember { mutableStateOf(NowPlayingSubSheet.NONE) }
    var extractedGlowColor by remember { mutableStateOf(colors.accentCyan) }

    // Extract ambient radial glow color from album artwork using AndroidX Palette
    LaunchedEffect(active.artworkUri) {
        if (active.artworkUri == null) {
            extractedGlowColor = colors.accentCyan
        } else {
            val dominant = withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(active.artworkUri)
                        .allowHardware(false)
                        .size(128)
                        .build()
                    val result = context.imageLoader.execute(req)
                    val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    bitmap?.let { bmp ->
                        val palette = Palette.from(bmp).generate()
                        val argb = palette.getVibrantColor(
                            palette.getLightVibrantColor(
                                palette.getDominantColor(0xFF38BDF8.toInt())
                            )
                        )
                        Color(argb)
                    }
                }.getOrNull()
            }
            extractedGlowColor = dominant ?: colors.accentCyan
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = colors.canvas
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            extractedGlowColor.copy(alpha = 0.28f),
                            colors.accentIndigo.copy(alpha = 0.10f),
                            colors.canvas
                        ),
                        center = Offset(540f, 440f),
                        radius = 950f
                    )
                )
                .navigationBarsPadding()
                .testTag("now_playing_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("now_playing_collapse")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Collapse Now Playing",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (active.mediaKind == MediaKind.VIDEO || active.mediaKind == MediaKind.STREAM) {
                                "BACKGROUND AUDIO"
                            } else {
                                "NOW PLAYING"
                            },
                            style = WaviorBadgeMonoStyle,
                            color = colors.accentCyan
                        )
                        if (active.album.isNotBlank()) {
                            Text(
                                text = active.album,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (active.mediaKind == MediaKind.VIDEO || active.mediaKind == MediaKind.STREAM) {
                        IconButton(
                            onClick = {
                                onDismiss()
                                viewModel.playerManager.openVideoPlayerSurface()
                            },
                            modifier = Modifier.testTag("now_playing_return_video")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Videocam,
                                contentDescription = "Switch back to video",
                                tint = colors.accentIndigo
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(48.dp))
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Large Album Artwork with Soft Radial Ambient Glow
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .widthIn(max = 340.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(22.dp))
                        .background(colors.canvas)
                ) {
                    if (active.artworkUri != null) {
                        AsyncImage(
                            model = active.artworkUri,
                            contentDescription = active.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_album_placeholder_1796758400072),
                            contentDescription = active.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Track Title & Artist
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = active.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = active.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Custom Interactive Waveform Scrubber (Compose Canvas)
                InteractiveWaveformScrubber(
                    trackSeed = active.uri,
                    progressFraction = playbackState.progressFraction,
                    positionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs,
                    onSeekTo = { targetMs -> viewModel.playerManager.seekTo(targetMs) }
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Transport Controls: Shuffle, Previous, Play/Pause, Next, Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.playerManager.toggleShuffle() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("np_shuffle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (playbackState.shuffleEnabled) colors.accentCyan else colors.textMuted
                        )
                    }

                    IconButton(
                        onClick = { viewModel.playerManager.skipPrevious() },
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("np_previous")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(colors.accentCyan, colors.accentIndigo))
                            )
                            .clickable { viewModel.playerManager.togglePlayPause() }
                            .testTag("np_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.playerManager.skipNext() },
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("np_next")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.playerManager.cycleRepeatMode() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("np_repeat")
                    ) {
                        val repeatIcon = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Filled.RepeatOne
                        } else {
                            Icons.Filled.Repeat
                        }
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = "Repeat Mode",
                            tint = if (playbackState.repeatMode != Player.REPEAT_MODE_OFF) colors.accentCyan else colors.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Quick-Action Row: 5-Band EQ & Bass Boost, Sleep Timer, Up Next Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val sleepLabel = when {
                        playbackState.sleepTimerEndOfTrack -> "End Track"
                        playbackState.sleepTimerRemainingMs != null -> formatDuration(playbackState.sleepTimerRemainingMs!!)
                        else -> "Sleep"
                    }

                    QuickToolPill(
                        icon = Icons.Filled.Equalizer,
                        label = if (playbackState.eqState.enabled) playbackState.eqState.presetName else "EQ & Bass",
                        active = playbackState.eqState.enabled,
                        testTag = "np_eq_button",
                        onClick = { activeSubSheet = NowPlayingSubSheet.EQUALIZER },
                        modifier = Modifier.weight(1f)
                    )

                    QuickToolPill(
                        icon = Icons.Filled.Bedtime,
                        label = sleepLabel,
                        active = playbackState.sleepTimerRemainingMs != null || playbackState.sleepTimerEndOfTrack,
                        testTag = "np_sleep_button",
                        onClick = { activeSubSheet = NowPlayingSubSheet.SLEEP_TIMER },
                        modifier = Modifier.weight(1f)
                    )

                    QuickToolPill(
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        label = "Up Next (${playbackState.queue.size})",
                        active = false,
                        testTag = "np_queue_button",
                        onClick = { activeSubSheet = NowPlayingSubSheet.QUEUE },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // 5-Band Equalizer & Bass Boost Sub-Sheet
    if (activeSubSheet == NowPlayingSubSheet.EQUALIZER) {
        ModalBottomSheet(
            onDismissRequest = { activeSubSheet = NowPlayingSubSheet.NONE },
            containerColor = colors.frostedSurface
        ) {
            val eq = playbackState.eqState
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("5-Band Equalizer", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Text(
                            text = if (eq.hardwareAttached) "Hardware AudioFX active" else "Active preset: ${eq.presetName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = eq.enabled,
                        onCheckedChange = { enabled ->
                            viewModel.playerManager.setEqEnabled(enabled)
                            viewModel.persistEqSettings(enabled, eq.presetName, eq.bassBoostStrength)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = colors.accentCyan
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(EqualizerUiState.presetNames) { preset ->
                        val selected = eq.presetName == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) colors.accentCyan.copy(alpha = 0.2f) else Color(0xFF171C28))
                                .border(
                                    0.5.dp,
                                    if (selected) colors.accentCyan else colors.hairline,
                                    RoundedCornerShape(50)
                                )
                                .clickable {
                                    if (preset != "Custom") {
                                        viewModel.playerManager.selectEqPreset(preset)
                                        viewModel.persistEqSettings(true, preset, eq.bassBoostStrength)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.accentCyan else colors.textSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                eq.bands.forEach { band ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = band.frequencyLabel,
                            style = WaviorTabularTimerStyle,
                            color = colors.textSecondary,
                            modifier = Modifier.width(62.dp)
                        )
                        Slider(
                            value = band.levelDb,
                            onValueChange = { level ->
                                viewModel.playerManager.updateEqBand(band.index, level)
                            },
                            onValueChangeFinished = {
                                viewModel.persistEqSettings(true, "Custom", eq.bassBoostStrength)
                            },
                            valueRange = -12f..12f,
                            colors = SliderDefaults.colors(
                                thumbColor = colors.accentCyan,
                                activeTrackColor = colors.accentCyan,
                                inactiveTrackColor = colors.hairline
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = String.format("%+.1f dB", band.levelDb),
                            style = WaviorTabularTimerStyle,
                            color = if (band.levelDb != 0f) colors.accentCyan else colors.textMuted,
                            modifier = Modifier.width(60.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                WaviorHairlineDivider()
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bass Boost",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${eq.bassBoostStrength / 10}%",
                        style = WaviorTabularTimerStyle,
                        color = colors.accentIndigo
                    )
                }
                Slider(
                    value = eq.bassBoostStrength.toFloat(),
                    onValueChange = { v -> viewModel.playerManager.updateBassBoost(v.toInt()) },
                    onValueChangeFinished = {
                        viewModel.persistEqSettings(true, eq.presetName, eq.bassBoostStrength)
                    },
                    valueRange = 0f..1000f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentIndigo,
                        activeTrackColor = colors.accentIndigo,
                        inactiveTrackColor = colors.hairline
                    )
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Sleep Timer Sub-Sheet
    if (activeSubSheet == NowPlayingSubSheet.SLEEP_TIMER) {
        ModalBottomSheet(
            onDismissRequest = { activeSubSheet = NowPlayingSubSheet.NONE },
            containerColor = colors.frostedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Sleep Timer", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                val options = listOf(
                    "Off" to { viewModel.playerManager.cancelSleepTimer() },
                    "15 minutes" to { viewModel.playerManager.setSleepTimerMinutes(15) },
                    "30 minutes" to { viewModel.playerManager.setSleepTimerMinutes(30) },
                    "45 minutes" to { viewModel.playerManager.setSleepTimerMinutes(45) },
                    "60 minutes" to { viewModel.playerManager.setSleepTimerMinutes(60) },
                    "End of current track" to { viewModel.playerManager.setSleepTimerEndOfTrack() }
                )
                options.forEach { (label, action) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF171C28))
                            .clickable {
                                action()
                                activeSubSheet = NowPlayingSubSheet.NONE
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Up Next Queue Sub-Sheet
    if (activeSubSheet == NowPlayingSubSheet.QUEUE) {
        ModalBottomSheet(
            onDismissRequest = { activeSubSheet = NowPlayingSubSheet.NONE },
            containerColor = colors.frostedSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Text(
                    text = "Up Next Queue (${playbackState.queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.height(340.dp)
                ) {
                    itemsIndexed(playbackState.queue, key = { idx, q -> "${q.uri}_$idx" }) { idx, item ->
                        val isCurrent = idx == playbackState.currentQueueIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.playerManager.jumpToQueueIndex(idx) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isCurrent) {
                                AnimatedEqualizerBars(isPlaying = playbackState.isPlaying)
                                Spacer(modifier = Modifier.width(12.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) colors.accentCyan else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (playbackState.queue.size > 1) {
                                IconButton(onClick = { viewModel.playerManager.removeFromQueue(idx) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove from queue", tint = colors.textMuted)
                                }
                            }
                        }
                        WaviorHairlineDivider(modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveWaveformScrubber(
    trackSeed: String,
    progressFraction: Float,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaviorColors.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progressFraction) }

    val amplitudes = remember(trackSeed) {
        val hash = abs(trackSeed.hashCode()).coerceAtLeast(1)
        List(56) { i ->
            val wave1 = sin((i * 0.37f) + (hash % 17)) * 0.35f
            val wave2 = sin((i * 0.89f) + (hash % 31)) * 0.25f
            val envelope = sin((i.toFloat() / 55f) * Math.PI).toFloat() * 0.35f
            (0.45f + wave1 + wave2 + envelope).coerceIn(0.16f, 1.0f)
        }
    }

    val effectiveFraction = if (isDragging) dragFraction else progressFraction.coerceIn(0f, 1f)
    val effectivePosMs = if (isDragging && durationMs > 0L) (dragFraction * durationMs).toLong() else positionMs

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        if (durationMs > 0L) {
                            onSeekTo((frac * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            isDragging = false
                            if (durationMs > 0L) {
                                onSeekTo((dragFraction * durationMs).toLong())
                            }
                        },
                        onDragCancel = { isDragging = false }
                    )
                }
                .testTag("waveform_scrubber")
        ) {
            val count = amplitudes.size
            val totalWidth = size.width
            val step = totalWidth / count
            val barWidth = (step * 0.56f).coerceAtLeast(2.dp.toPx())
            val playedX = totalWidth * effectiveFraction

            val activeBrush = Brush.verticalGradient(
                colors = listOf(colors.accentCyan, colors.accentIndigo)
            )
            val inactiveColor = Color(0xFF2B3245)

            amplitudes.forEachIndexed { idx, amp ->
                val x = idx * step + (step - barWidth) / 2f
                val barHeight = (size.height * amp).coerceAtLeast(6.dp.toPx())
                val top = (size.height - barHeight) / 2f
                val isPlayed = (x + barWidth / 2f) <= playedX
                val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

                if (isPlayed) {
                    drawRoundRect(
                        brush = activeBrush,
                        topLeft = Offset(x, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner
                    )
                } else {
                    drawRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(x, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = corner
                    )
                }
            }

            // Luminous playhead needle
            drawLine(
                color = Color.White,
                start = Offset(playedX, 2.dp.toPx()),
                end = Offset(playedX, size.height - 2.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(effectivePosMs),
                style = WaviorTabularTimerStyle,
                color = colors.accentCyan
            )
            Text(
                text = formatDuration(durationMs),
                style = WaviorTabularTimerStyle,
                color = colors.textMuted
            )
        }
    }
}

@Composable
private fun QuickToolPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaviorColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) colors.accentCyan.copy(alpha = 0.16f) else colors.frostedSurface)
            .border(
                0.5.dp,
                if (active) colors.accentCyan.copy(alpha = 0.6f) else colors.hairline,
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) colors.accentCyan else colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) colors.accentCyan else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
