package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.garden.R
import com.example.garden.musicplayer.MusicDisplayMode
import com.example.garden.ui.components.icons.ChevronForward
import com.example.garden.ui.components.icons.FavouriteIco
import com.example.garden.ui.components.icons.HeadphonesIco
import com.example.garden.ui.components.icons.PauseIco
import com.example.garden.ui.components.icons.PlayArrowFilledIco
import com.example.garden.ui.components.icons.SmartDisplayIco
import com.example.garden.ui.theme.dimens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
private fun rememberPressScale(source: InteractionSource, pressedScale: Float = 0.9f): State<Float> {
    val isPressed by source.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "pressScale"
    )
}

/** Иконка play/pause со сменой «со сжатием». Общая для большой кнопки и мини-плеера. */
@Composable
fun AnimatedPlayPauseIcon(isPlaying: Boolean, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = isPlaying,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.5f)) togetherWith
                    (fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.5f))
        },
        label = "playPauseIcon"
    ) { playing ->
        Icon(
            imageVector = if (playing) PauseIco else PlayArrowFilledIco,
            contentDescription = stringResource(if (playing) R.string.playerPause else R.string.playerPlay),
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

@Composable
fun PlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onClick: () -> Unit,
    colors: PlayerColors,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
) {
    val source = remember { MutableInteractionSource() }
    val press = rememberPressScale(source, 0.92f)
    // играет → скруглённый квадрат, пауза → круг
    val corner by animateDpAsState(
        targetValue = if (isPlaying) 26.dp else size / 2,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "playCorner"
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .clip(RoundedCornerShape(corner))
            .background(colors.accent)
            .clickable(
                interactionSource = source,
                indication = ripple(color = colors.onAccent),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedPlayPauseIcon(isPlaying, colors.onAccent, 36.dp)
        if (isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.size(size - 12.dp),
                color = colors.onAccent.copy(alpha = 0.45f),
                strokeWidth = 3.dp
            )
        }
    }
}

/** Prev/Next: при нажатии иконка «толкается» в сторону движения. */
@Composable
fun TransportButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    nudgeDirection: Int, // -1 назад, +1 вперёд
    onClick: () -> Unit,
    colors: PlayerColors,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) {
    val source = remember { MutableInteractionSource() }
    val press = rememberPressScale(source)
    val nudge = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val nudgePx = with(LocalDensity.current) { 8.dp.toPx() }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
                translationX = nudge.value
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
            ) {
                onClick()
                scope.launch {
                    nudge.snapTo(0f)
                    nudge.animateTo(nudgeDirection * nudgePx, tween(90))
                    nudge.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 500f))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.content.copy(alpha = if (enabled) 1f else 0.35f),
            modifier = Modifier.size(32.dp)
        )
    }
}

/** Повтор, текст песни: нажатие, заливка во включённом состоянии, затемнение при disabled. */
@Composable
fun PlayerToggleButton(
    icon: ImageVector,
    contentDescription: String,
    checked: Boolean,
    onClick: () -> Unit,
    colors: PlayerColors,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val press = rememberPressScale(source)
    val container by animateColorAsState(
        if (checked) colors.accent.copy(alpha = 0.22f) else Color.Transparent, tween(200), label = "toggleBg"
    )
    val tint by animateColorAsState(
        when {
            !enabled -> colors.content.copy(alpha = 0.3f)
            checked -> colors.accent
            else -> colors.contentVariant
        },
        tween(200), label = "toggleTint"
    )
    Box(
        modifier = modifier
            .size(MaterialTheme.dimens.minButtonHeight)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, Modifier.size(26.dp), tint)
    }
}

@Composable
fun FavouriteButton(
    favourite: Boolean,
    onClick: () -> Unit,
    colors: PlayerColors,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val press = rememberPressScale(source)
    val bounce = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(favourite) {
        if (!first && favourite) {
            bounce.snapTo(0.55f)
            bounce.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 400f))
        }
        first = false
    }
    val tint by animateColorAsState(
        if (favourite) colors.accent else colors.contentVariant, tween(200), label = "favTint"
    )
    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                val s = press.value * bounce.value
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = FavouriteIco,
            contentDescription = stringResource(
                if (favourite) R.string.musicFavouriteRemove else R.string.musicFavouriteAdd
            ),
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
    }
}

/** Нижняя полоса «Далее», открывает очередь. */
@Composable
fun NextUpBar(
    onClick: () -> Unit,
    colors: PlayerColors,
    insetBottom: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerNextUpBarHeight + insetBottom)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(colors.content.copy(alpha = 0.10f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(bottom = insetBottom),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = ChevronForward,
                contentDescription = null,
                tint = colors.content,
                modifier = Modifier
                    .size(MaterialTheme.dimens.iconMedium)
                    .rotate(-90f) // стрелка вверх: отдельная иконка не нужна
            )
            Text(
                text = stringResource(R.string.musicNextUp),
                style = MaterialTheme.typography.titleSmall,
                color = colors.content,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

/** Переключатель «Трек / Видео»: только иконки, чёрная плашка 50%, индикатор цвета чуть насыщеннее фона. */
@Composable
fun PlayerModeCapsule(
    mode: MusicDisplayMode,
    onSelect: (MusicDisplayMode) -> Unit,
    colors: PlayerColors,
    modifier: Modifier = Modifier,
) {
    val segmentWidth = 56.dp
    val indicator by animateFloatAsState(
        targetValue = if (mode == MusicDisplayMode.Video) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "modeIndicator"
    )
    Box(
        modifier = modifier
            .width(segmentWidth * 2)
            .height(36.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
    ) {
        Box(
            Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .offset { IntOffset((indicator * segmentWidth.toPx()).roundToInt(), 0) }
                .padding(3.dp)
                .clip(CircleShape)
                .background(colors.selection)
        )
        Row(Modifier.fillMaxSize()) {
            ModeSegment(
                icon = HeadphonesIco,
                description = stringResource(R.string.musicModeAudio),
                selected = mode == MusicDisplayMode.Audio,
                colors = colors,
                onClick = { onSelect(MusicDisplayMode.Audio) },
                modifier = Modifier.weight(1f)
            )
            ModeSegment(
                icon = SmartDisplayIco,
                description = stringResource(R.string.musicModeVideo),
                selected = mode == MusicDisplayMode.Video,
                colors = colors,
                onClick = { onSelect(MusicDisplayMode.Video) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ModeSegment(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    colors: PlayerColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(
        if (selected) colors.content else colors.contentVariant, tween(200), label = "segmentTint"
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
    }
}
