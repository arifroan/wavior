package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.formatDuration
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.WaviorBadgeMonoStyle
import com.example.ui.theme.WaviorTabularTimerStyle
import kotlin.math.roundToInt

enum class VideoGestureHudType { BRIGHTNESS, VOLUME }

enum class SeekSide { LEFT, RIGHT }

data class VideoGestureHudState(
    val type: VideoGestureHudType,
    val percent: Int
)

data class DoubleTapSeekFeedback(
    val side: SeekSide,
    val accumulatedSeconds: Int,
    val targetPositionMs: Long,
    val burstVersion: Int
)

/**
 * Reads the active window brightness if overridden, otherwise falls back to the
 * device system brightness setting (0..255) normalized into 0.02f..1.0f.
 */
fun readInitialScreenBrightness(context: Context, activity: Activity?): Float {
    val windowBrightness = activity?.window?.attributes?.screenBrightness
    if (windowBrightness != null && windowBrightness in 0.01f..1.0f) {
        return windowBrightness
    }
    val systemRaw = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    }.getOrDefault(128)
    val normalized = if (systemRaw > 255) {
        (systemRaw / 4095f).coerceIn(0.02f, 1.0f)
    } else {
        (systemRaw / 255f).coerceIn(0.02f, 1.0f)
    }
    return normalized
}

fun applyWindowBrightness(activity: Activity?, brightness: Float) {
    val window = activity?.window ?: return
    val lp = window.attributes
    lp.screenBrightness = brightness.coerceIn(0.01f, 1.0f)
    window.attributes = lp
}

fun restoreWindowBrightness(activity: Activity?, originalBrightness: Float) {
    val window = activity?.window ?: return
    val lp = window.attributes
    lp.screenBrightness = originalBrightness
    window.attributes = lp
}

fun currentWindowBrightnessOrDefault(activity: Activity?): Float {
    return activity?.window?.attributes?.screenBrightness
        ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
}

/**
 * Full-screen transparent gesture capture layer supporting:
 * - Left-half vertical swipe -> screen brightness
 * - Right-half vertical swipe -> media volume
 * - Left/right double-tap (plus rapid tap continuation) -> cumulative seek (-Ns / +Ns)
 * - Single tap -> toggle auto-hiding HUD controls
 */
@Composable
fun VideoPlayerGestureLayer(
    isLocked: Boolean,
    activeSeekSide: SeekSide?,
    audioManager: AudioManager,
    readBrightness: () -> Float,
    onBrightnessUpdate: (Float) -> Unit,
    onVolumeUpdate: (Float) -> Unit,
    onVerticalDragEnd: () -> Unit,
    onSeekBurst: (SeekSide) -> Unit,
    onSingleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current

    val currentLocked by rememberUpdatedState(isLocked)
    val currentSeekSide by rememberUpdatedState(activeSeekSide)
    val latestReadBrightness by rememberUpdatedState(readBrightness)
    val latestBrightnessUpdate by rememberUpdatedState(onBrightnessUpdate)
    val latestVolumeUpdate by rememberUpdatedState(onVolumeUpdate)
    val latestVerticalDragEnd by rememberUpdatedState(onVerticalDragEnd)
    val latestSeekBurst by rememberUpdatedState(onSeekBurst)
    val latestSingleTap by rememberUpdatedState(onSingleTap)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("video_gesture_layer")
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        val activeSide = currentSeekSide
                        if (!currentLocked && activeSide != null) {
                            val tappedSide = if (offset.x >= size.width / 2f) SeekSide.RIGHT else SeekSide.LEFT
                            if (tappedSide == activeSide) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestSeekBurst(tappedSide)
                                return@detectTapGestures
                            }
                        }
                        latestSingleTap()
                    },
                    onDoubleTap = { offset ->
                        if (currentLocked) return@detectTapGestures
                        val side = if (offset.x >= size.width / 2f) SeekSide.RIGHT else SeekSide.LEFT
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestSeekBurst(side)
                    }
                )
            }
            .pointerInput(Unit) {
                var gestureActive = false
                var dragIsLeft = true
                var dragBrightness = 0.5f
                var dragVolumeFloat = 0.5f
                var lastAppliedVolumeStep = -1
                var maxVol = 15
                var hitBoundaryHaptic = false

                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        if (currentLocked) {
                            gestureActive = false
                            return@detectVerticalDragGestures
                        }
                        // Ignore drags starting on top/bottom system edge gesture zones
                        val edgeDeadzonePx = 28.dp.toPx()
                        if (offset.y < edgeDeadzonePx || offset.y > size.height - edgeDeadzonePx) {
                            gestureActive = false
                            return@detectVerticalDragGestures
                        }

                        gestureActive = true
                        hitBoundaryHaptic = false
                        dragIsLeft = offset.x < size.width / 2f
                        if (dragIsLeft) {
                            dragBrightness = latestReadBrightness().coerceIn(0.01f, 1.0f)
                        } else {
                            maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            lastAppliedVolumeStep = curVol
                            dragVolumeFloat = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                        }
                    },
                    onDragEnd = {
                        if (gestureActive) {
                            latestVerticalDragEnd()
                        }
                        gestureActive = false
                    },
                    onDragCancel = {
                        if (gestureActive) {
                            latestVerticalDragEnd()
                        }
                        gestureActive = false
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (!gestureActive || currentLocked) return@detectVerticalDragGestures
                        change.consume()

                        val effectiveTravelPx = (size.height * 0.62f).coerceAtLeast(160f)
                        val deltaFraction = -dragAmount / effectiveTravelPx

                        if (dragIsLeft) {
                            val nextBrightness = (dragBrightness + deltaFraction).coerceIn(0.01f, 1.0f)
                            val atBound = nextBrightness <= 0.01f || nextBrightness >= 1.0f
                            if (atBound && !hitBoundaryHaptic) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                hitBoundaryHaptic = true
                            } else if (!atBound) {
                                hitBoundaryHaptic = false
                            }
                            dragBrightness = nextBrightness
                            latestBrightnessUpdate(dragBrightness)
                        } else {
                            val nextVolume = (dragVolumeFloat + deltaFraction).coerceIn(0f, 1f)
                            val atBound = nextVolume <= 0f || nextVolume >= 1f
                            if (atBound && !hitBoundaryHaptic) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                hitBoundaryHaptic = true
                            } else if (!atBound) {
                                hitBoundaryHaptic = false
                            }
                            dragVolumeFloat = nextVolume
                            val targetStep = (dragVolumeFloat * maxVol).roundToInt().coerceIn(0, maxVol)
                            if (targetStep != lastAppliedVolumeStep) {
                                lastAppliedVolumeStep = targetStep
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                            }
                            latestVolumeUpdate(dragVolumeFloat)
                        }
                    }
                )
            }
    )
}

/**
 * Center OLED smoked-glass pill displaying live Brightness or Volume progress during vertical swipes.
 */
@Composable
fun BrightnessVolumeGestureHud(
    hudState: VideoGestureHudState?,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaviorColors.current

    AnimatedVisibility(
        visible = hudState != null,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220)),
        modifier = modifier
    ) {
        val state = hudState ?: return@AnimatedVisibility
        val isBrightness = state.type == VideoGestureHudType.BRIGHTNESS
        val clampedPercent = state.percent.coerceIn(0, 100)
        val animatedFill by animateFloatAsState(
            targetValue = clampedPercent / 100f,
            animationSpec = tween(durationMillis = 60),
            label = "gesture_hud_progress"
        )

        val icon = when {
            isBrightness && clampedPercent < 35 -> Icons.Filled.BrightnessLow
            isBrightness && clampedPercent < 70 -> Icons.Filled.BrightnessMedium
            isBrightness -> Icons.Filled.BrightnessHigh
            clampedPercent == 0 -> Icons.AutoMirrored.Filled.VolumeOff
            clampedPercent < 50 -> Icons.AutoMirrored.Filled.VolumeDown
            else -> Icons.AutoMirrored.Filled.VolumeUp
        }

        val label = when {
            isBrightness -> "Brightness"
            clampedPercent == 0 -> "Muted"
            else -> "Volume"
        }

        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xEB0A0C12))
                .border(0.5.dp, Color(0x2EFFFFFF), RoundedCornerShape(22.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .testTag("video_gesture_hud"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (!isBrightness && clampedPercent == 0) colors.textSecondary else colors.accentCyan,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.width(136.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "$clampedPercent%",
                            style = WaviorTabularTimerStyle,
                            color = colors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(136.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x26FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedFill)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(colors.accentCyan, colors.accentIndigo)
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Curved half-screen OLED radial feedback overlay for double-tap left/right seek bursts.
 */
@Composable
fun DoubleTapSeekOverlay(
    feedback: DoubleTapSeekFeedback?,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaviorColors.current

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = feedback != null,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.45f)
                .align(
                    if (feedback?.side == SeekSide.LEFT) Alignment.CenterStart else Alignment.CenterEnd
                )
        ) {
            val state = feedback ?: return@AnimatedVisibility
            val isRight = state.side == SeekSide.RIGHT

            // Trigger chevron cascade and ripple pulse on every burst increment
            val pulse = remember { Animatable(0f) }
            LaunchedEffect(state.burstVersion) {
                pulse.snapTo(0f)
                pulse.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("video_double_tap_seek_overlay"),
                contentAlignment = Alignment.Center
            ) {
                // Curved translucent OLED radial glow on left or right edge
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerX = if (isRight) size.width * 1.15f else -size.width * 0.15f
                    val centerY = size.height * 0.5f
                    val baseRadius = size.height.coerceAtLeast(size.width) * 0.72f
                    val animatedRadius = baseRadius * (0.78f + 0.22f * pulse.value)

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.accentCyan.copy(alpha = 0.22f * (1f - 0.35f * pulse.value)),
                                Color(0x88000000),
                                Color.Transparent
                            ),
                            center = Offset(centerX, centerY),
                            radius = animatedRadius
                        ),
                        radius = animatedRadius,
                        center = Offset(centerX, centerY)
                    )
                }

                // Cascading chevron indicator + cumulative seconds + target timestamp
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((-6).dp)
                    ) {
                        val chevronIcon = if (isRight) Icons.Filled.ChevronRight else Icons.Filled.ChevronLeft
                        val indices = if (isRight) listOf(0, 1, 2) else listOf(2, 1, 0)
                        indices.forEach { order ->
                            val phase = ((pulse.value * 1.6f) - order * 0.22f).coerceIn(0f, 1f)
                            val chevronAlpha = (0.30f + 0.70f * kotlin.math.sin(phase * Math.PI).toFloat())
                                .coerceIn(0.30f, 1f)
                            Icon(
                                imageVector = chevronIcon,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier
                                    .size(28.dp)
                                    .alpha(chevronAlpha)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val sign = if (isRight) "+" else "-"
                    Text(
                        text = "$sign${state.accumulatedSeconds}s",
                        style = WaviorTabularTimerStyle.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.textPrimary
                    )

                    if (durationMs > 0L) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${formatDuration(state.targetPositionMs)} / ${formatDuration(durationMs)}",
                            style = WaviorBadgeMonoStyle,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
