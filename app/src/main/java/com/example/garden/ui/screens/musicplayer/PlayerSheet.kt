package com.example.garden.ui.screens.musicplayer

import android.widget.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.garden.R
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.artistNames
import com.example.garden.ui.theme.spacing

enum class PlayerPanel { Queue, Lyrics }

/**
 * Шторка: полоса-ручка + заголовок сверху (за неё тянут вниз, чтобы закрыть), ниже содержимое.
 * Тянется только шапка, поэтому прокрутка списка внутри не конфликтует с закрытием.
 *
 * @param onDragDelta     смещение пальца по вертикали, px
 * @param onDragStopped   скорость на отпускании, px/с (+ вниз)
 */
@Composable
fun PlayerSheetSurface(
    shape: Shape,
    title: String,
    contentColor: Color,
    startPadding: Dp,
    endPadding: Dp,
    onClose: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragStopped: (velocity: Float) -> Unit,
    background: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .pointerInput(Unit) { detectTapGestures { } } // касания не уходят под шторку
    ) {
        background()
        Column(Modifier.fillMaxSize()) {
            SheetHeader(title, contentColor, startPadding, endPadding, onClose, onDragDelta, onDragStopped)
            content()
        }
    }
}

@Composable
private fun SheetHeader(
    title: String,
    contentColor: Color,
    startPadding: Dp,
    endPadding: Dp,
    onClose: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragStopped: (Float) -> Unit,
) {
    val latestDelta by rememberUpdatedState(onDragDelta)
    val latestStopped by rememberUpdatedState(onDragStopped)
    val dragState = rememberDraggableState { latestDelta(it) }
    val closeLabel = stringResource(R.string.musicSheetClose)

    Box(
        Modifier
            .fillMaxWidth()
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { latestStopped(it) }
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .clickable(onClickLabel = closeLabel, onClick = onClose)
                .padding(vertical = MaterialTheme.spacing.small),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(width = 32.dp, height = 4.dp)
                    .background(contentColor.copy(alpha = 0.4f), CircleShape)
            )
        }
        if (title.isNotBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = startPadding, end = endPadding, bottom = 10.dp)
            ) {
                Spacer(modifier = Modifier.fillMaxWidth().height(MaterialTheme.spacing.small * 2 + 4.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Шапка «свёрнутого» плеера над шторкой: на месте квадрата лежит общая обложка хоста,
 * правее название, авторы и play. Тап по шапке закрывает шторку.
 */
@Composable
fun FoldedPlayerHeader(
    track: ObjectData.Card.Music,
    isPlaying: Boolean,
    colors: PlayerColors,
    artRect: Rect,
    insets: PlayerInsets,
    onClick: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val top = with(density) { artRect.top.toDp() }
    val height = with(density) { artRect.height.toDp() }
    val start = with(density) { artRect.left.toDp() }
    val end = with(density) { insets.right.toDp() } + 8.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = top)
            .height(height)
            .clickable(onClick = onClick)
            .padding(start = start, end = end),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(height + 12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artistNames().joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.contentVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onTogglePlay) {
            AnimatedPlayPauseIcon(isPlaying = isPlaying, tint = colors.content, size = 28.dp)
        }
    }
}
