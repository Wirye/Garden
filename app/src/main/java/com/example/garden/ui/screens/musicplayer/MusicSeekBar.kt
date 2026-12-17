package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.util.Locale

/** Подключает полоску к потоку позиции: только этот кусок перерисовывается 4 раза в секунду. */
@Composable
fun ConnectedSeekBar(
    positionMs: Flow<Long>,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    colors: PlayerColors,
    modifier: Modifier = Modifier,
) {
    val pos by positionMs.collectAsStateWithLifecycle(initialValue = 0L)
    MusicSeekBar(pos, durationMs, onSeek, colors, modifier)
}

@Composable
fun MusicSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    colors: PlayerColors,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    var scrub by remember { mutableStateOf<Float?>(null) } // пока тянем
    var hold by remember { mutableStateOf<Float?>(null) }  // после отпускания, пока позиция не догонит
    LaunchedEffect(hold) {
        if (hold != null) {
            delay(600)
            hold = null
        }
    }

    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentDuration by rememberUpdatedState(durationMs)

    val actual = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    // позиция приходит раз в 250 мс; линейная анимация на тот же период даёт плавное движение
    val smooth = animateFloatAsState(actual, tween(260, easing = LinearEasing), label = "seekFraction")
    val grow = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "seekGrow"
    )

    val shownFraction = scrub ?: hold ?: actual
    val shownMs = (shownFraction * durationMs).toLong()
    val withHours = durationMs >= 3_600_000L

    Column(modifier) {
        val rangeFraction = scrub ?: hold ?: actual
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(rangeFraction, 0f..1f)
                    setProgress { v ->
                        if (currentDuration > 0L) currentOnSeek((v.coerceIn(0f, 1f) * currentDuration).toLong())
                        true
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        pressed = true
                        var f = (down.position.x / size.width).coerceIn(0f, 1f)
                        scrub = f
                        var finished = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume() // родительский draggable (свайп вниз) не должен перехватить жест
                                if (!change.pressed) {
                                    finished = true
                                    break
                                }
                                f = (change.position.x / size.width).coerceIn(0f, 1f)
                                scrub = f
                            }
                        } finally {
                            pressed = false
                            scrub = null
                        }
                        if (finished) {
                            hold = f
                            val d = currentDuration
                            if (d > 0L) currentOnSeek((f * d).toLong())
                        }
                    }
                }
        ) {
            val g = grow.value
            val f = (scrub ?: hold ?: smooth.value).coerceIn(0f, 1f)

            val barH = lerp(8.dp.toPx(), 14.dp.toPx(), g)
            val gap = lerp(4.dp.toPx(), 6.dp.toPx(), g)
            val thumbW = lerp(4.dp.toPx(), 6.dp.toPx(), g)
            val thumbH = lerp(24.dp.toPx(), 34.dp.toPx(), g)

            val w = size.width
            val cy = size.height / 2f
            val tx = (f * w).coerceIn(thumbW / 2f, w - thumbW / 2f)

            val activeEnd = tx - gap - thumbW / 2f
            if (activeEnd > 0f) {
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset(0f, cy - barH / 2f),
                    size = Size(activeEnd, barH),
                    cornerRadius = CornerRadius(barH / 2f)
                )
            }
            drawRoundRect(
                color = colors.accent,
                topLeft = Offset(tx - thumbW / 2f, cy - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f)
            )
            val trackStart = tx + thumbW / 2f + gap
            if (trackStart < w) {
                drawRoundRect(
                    color = colors.content.copy(alpha = 0.22f),
                    topLeft = Offset(trackStart, cy - barH / 2f),
                    size = Size(w - trackStart, barH),
                    cornerRadius = CornerRadius(barH / 2f)
                )
            }
            drawCircle(colors.accent, 2.5.dp.toPx(), Offset(w - barH / 2f, cy))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = formatPlayerTime(shownMs, withHours),
                style = MaterialTheme.typography.labelMedium,
                color = colors.contentVariant
            )
            Text(
                text = formatPlayerTime(durationMs, withHours),
                style = MaterialTheme.typography.labelMedium,
                color = colors.contentVariant
            )
        }
    }
}

fun formatPlayerTime(ms: Long, withHours: Boolean): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return if (withHours) {
        String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }
}
