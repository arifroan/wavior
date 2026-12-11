package com.example.ui.components

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.example.ui.theme.LocalWaviorColors
import com.example.ui.theme.SpaceGroteskFamily

@Composable
fun rememberVideoCoilImageLoader(): ImageLoader {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        WaviorCoilLoader.get(context)
    }
}

private object WaviorCoilLoader {
    @Volatile
    private var loader: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return loader ?: synchronized(this) {
            loader ?: ImageLoader.Builder(context.applicationContext)
                .components {
                    add(VideoFrameDecoder.Factory())
                }
                .crossfade(true)
                .build()
                .also { loader = it }
        }
    }
}

@Composable
fun WaviorWordmark(modifier: Modifier = Modifier) {
    val colors = LocalWaviorColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(modifier = Modifier.size(26.dp)) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.08f, h * 0.56f)
                lineTo(w * 0.24f, h * 0.24f)
                lineTo(w * 0.42f, h * 0.80f)
                lineTo(w * 0.60f, h * 0.18f)
                lineTo(w * 0.78f, h * 0.68f)
                lineTo(w * 0.94f, h * 0.42f)
            }
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    colors = listOf(colors.accentCyan, colors.accentIndigo),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                style = Stroke(
                    width = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
        Text(
            text = "Wavior",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp
            ),
            color = colors.textPrimary
        )
    }
}

@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = LocalWaviorColors.current.accentCyan,
    secondaryColor: Color = LocalWaviorColors.current.accentIndigo
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar3"
    )

    val levels = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.32f, 0.55f, 0.28f)

    Canvas(modifier = modifier.size(width = 18.dp, height = 16.dp)) {
        val barWidth = size.width / 5f
        val gap = barWidth
        val brush = Brush.verticalGradient(listOf(barColor, secondaryColor))
        levels.forEachIndexed { idx, level ->
            val barHeight = (size.height * level).coerceAtLeast(3.dp.toPx())
            val x = idx * (barWidth + gap)
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun WaviorHairlineDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = 0.5.dp
) {
    val colors = LocalWaviorColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(colors.hairline)
    )
}
