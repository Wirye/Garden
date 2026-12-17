package com.example.garden.ui.screens.musicplayer

import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.R
import com.example.garden.database.entities.ImageData
import com.example.garden.musicplayer.ParsedLyrics
import com.example.garden.musicplayer.SyncedLine
import com.example.garden.musicplayer.activeIndexAt
import com.example.garden.musicplayer.parseLyrics
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

private const val LYRICS_SCRIM_ALPHA = 0.55f

/**
 * Текст песни. Synced (LRC): активная строка яркая, список едет за ней, тап по строке перематывает трек.
 * Обычный текст просто прокручивается. Цвета белые: фон всегда тёмный (размытая обложка + затемнение).
 */
@Composable
fun LyricsView(
    lyrics: String?,
    positionMs: Flow<Long>,
    onSeekTo: (Long) -> Unit,
    startPadding: Dp,
    endPadding: Dp,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val parsed = remember(lyrics) { if (lyrics.isNullOrBlank()) null else parseLyrics(lyrics) }
    when (parsed) {
        null -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.musicLyricsEmpty),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
        is ParsedLyrics.Plain -> PlainLyricsList(parsed.lines, modifier, startPadding, endPadding, bottomInset)
        is ParsedLyrics.Synced -> SyncedLyricsList(parsed.lines, positionMs, onSeekTo, modifier, startPadding, endPadding)
    }
}

@Composable
private fun SyncedLyricsList(
    lines: List<SyncedLine>,
    positionMs: Flow<Long>,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier,
    startPadding: Dp,
    endPadding: Dp,
) {
    val listState = rememberLazyListState()
    val position by positionMs.collectAsStateWithLifecycle(initialValue = 0L)
    val active by remember(lines) { derivedStateOf { lines.activeIndexAt(position) } }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var firstScroll by remember(lines) { mutableStateOf(true) }

    // Активная строка стоит на ~28% высоты (за это отвечает верхний отступ списка).
    LaunchedEffect(active, lines) {
        if (dragged) return@LaunchedEffect // пользователь листает сам
        val target = active.coerceAtLeast(0)
        if (firstScroll) {
            listState.scrollToItem(target)
            firstScroll = false
        } else {
            val fs = listState.firstVisibleItemIndex
            val lt = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: fs
            val sr = (lt - fs) / 2
            listState.animateScrollToItem((target - sr).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = startPadding,
                end = endPadding,
                bottom = maxHeight * 0.72f
            )
        ) {
            itemsIndexed(lines, key = { index, _ -> index }) { index, line ->
                SyncedLyricLine(
                    text = line.text,
                    active = index == active,
                    onClick = { onSeekTo(line.timeMs) }
                )
            }
        }
    }
}

@Composable
private fun SyncedLyricLine(text: String, active: Boolean, onClick: () -> Unit) {
    val color by animateColorAsState(
        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.4f),
        animationSpec = tween(250),
        label = "lyricLineColor"
    )
    Text(
        text = text.ifBlank { stringResource(R.string.musicLyricsInstrumental) }, // пустая строка = инструментал
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    )
}

@Composable
private fun PlainLyricsList(
    lines: List<String>,
    modifier: Modifier,
    startPadding: Dp,
    endPadding: Dp,
    bottomInset: Dp,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = startPadding, end = endPadding, bottom = bottomInset + 32.dp
        )
    ) {
        items(lines.size) { i ->
            val line = lines[i]
            if (line.isBlank()) {
                Spacer(Modifier.height(16.dp))
            } else {
                Text(
                    text = line,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/** Текст поверх баннера (2 panel и Fullscreen): окно не рисуется, края плавно гаснут. */
@Composable
fun LyricsOverlay(
    rect: Rect,
    alpha: () -> Float,
    lyrics: String?,
    positionMs: Flow<Long>,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .graphicsLayer { this.alpha = alpha() }
            .fadingVerticalEdges()
    ) {
        LyricsView(
            lyrics = lyrics,
            positionMs = positionMs,
            onSeekTo = onSeekTo,
            startPadding = 8.dp,
            endPadding = 8.dp,
            bottomInset = 0.dp
        )
    }
}

/** Затемнение заблюренного баннера под текстом. Лежит между обложкой и интерфейсом. */
@Composable
fun LyricsBannerScrim(rect: Rect, alpha: () -> Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .drawBehind { drawRect(Color.Black.copy(alpha = LYRICS_SCRIM_ALPHA * alpha())) }
    )
}

/**
 * Фон шторки текста: та же обложка (из кэша Coil, без повторной загрузки), растянутая Crop на всю шторку
 * без искажений и обрезанная её границами, плюс затемнение.
 */
@Composable
fun BlurredArtworkBackground(image: ImageData?, modifier: Modifier = Modifier) {
    Box(modifier.clipToBounds()) {
        Box(Modifier.fillMaxSize().blur(40.dp, BlurredEdgeTreatment.Rectangle)) {
            ArtworkImage(image, Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = LYRICS_SCRIM_ALPHA)))
    }
}

/** Верхний и нижний край содержимого плавно уходят в прозрачность. */
fun Modifier.fadingVerticalEdges(length: Dp = 32.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val l = length.toPx().coerceAtMost(size.height / 2f)
        drawRect(
            brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = l),
            size = Size(size.width, l),
            blendMode = BlendMode.DstIn
        )
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Black, Color.Transparent), startY = size.height - l, endY = size.height
            ),
            topLeft = Offset(0f, size.height - l),
            size = Size(size.width, l),
            blendMode = BlendMode.DstIn
        )
    }
