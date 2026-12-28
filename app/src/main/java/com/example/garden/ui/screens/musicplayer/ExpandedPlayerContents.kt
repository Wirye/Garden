package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.garden.R
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.MusicDisplayMode
import com.example.garden.musicplayer.MusicPlayerState
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.ui.components.icons.ChevronForward
import com.example.garden.ui.components.icons.ChevronForwardText
import com.example.garden.ui.components.icons.DownloadIco2
import com.example.garden.ui.components.icons.LyricsIco
import com.example.garden.ui.components.icons.RepeatIco
import com.example.garden.ui.components.icons.RepeatOneIco
import com.example.garden.ui.components.icons.SkipNextFilledIco
import com.example.garden.ui.components.icons.SkipPreviousFilledIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.utils.canBeDownloaded
import com.example.garden.utils.isLocalId
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow

@Immutable
class PlayerActions(
    val onCollapse: () -> Unit,
    val onSelectMode: (MusicDisplayMode) -> Unit,
    val onTogglePlay: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onToggleRepeat: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onToggleFavourite: () -> Unit,
    val onDownload: () -> Unit,
    val onOpenLyrics: () -> Unit,
    val onOpenQueue: () -> Unit,
    val onOpenArtist: (String) -> Unit,
    val lyricsOpen: Boolean = false,
) {
    /** Те же действия, но каждое сперва вызывает block (Fullscreen: сброс таймера автоскрытия). */
    fun withInteraction(block: () -> Unit) = PlayerActions(
        onCollapse = { block(); onCollapse() },
        onSelectMode = { block(); onSelectMode(it) },
        onTogglePlay = { block(); onTogglePlay() },
        onPrevious = { block(); onPrevious() },
        onNext = { block(); onNext() },
        onToggleRepeat = { block(); onToggleRepeat() },
        onSeek = { block(); onSeek(it) },
        onToggleFavourite = { block(); onToggleFavourite() },
        onDownload = { block(); onDownload() },
        onOpenLyrics = { block(); onOpenLyrics() },
        onOpenQueue = { block(); onOpenQueue() },
        onOpenArtist = { block(); onOpenArtist(it) },
        lyricsOpen = lyricsOpen,
    )
}

// ───────────── Portrait ─────────────

@Composable
fun ExpandedPortraitContent(
    track: ObjectData.Card.Music,
    state: MusicPlayerState,
    colors: PlayerColors,
    metrics: PortraitMetrics,
    queueAvailable: Boolean,
    favourite: Boolean,
    positionMs: Flow<Long>,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val insets = metrics.insets
    val left = with(density) { insets.left.toDp() }
    val right = with(density) { insets.right.toDp() }
    val insetBottom = with(density) { insets.bottom.toDp() }
    val infoHeight = with(density) { metrics.infoBlockHeightPx.toDp() }

    Box(modifier.fillMaxSize()) {
        PlayerTopBar(state, colors, insets, actions, Modifier.align(Alignment.TopCenter))

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(infoHeight),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            TrackHeader(
                track, favourite, colors, actions,
                Modifier.padding(start = left + PlayerSideMargin, end = right + PlayerSideMargin)
            )
            ConnectedSeekBar(
                positionMs = positionMs,
                durationMs = state.durationMs,
                onSeek = actions.onSeek,
                colors = colors,
                modifier = Modifier.padding(start = left + PlayerSideMargin, end = right + PlayerSideMargin)
            )
            PlayerControlsRow(
                track, state, colors, actions, compact = false,
                modifier = Modifier.padding(start = left + 16.dp, end = right + 16.dp)
            )
            if (queueAvailable) {
                NextUpBar(onClick = actions.onOpenQueue, colors = colors, insetBottom = insetBottom)
            } else {
                Spacer(Modifier.height(16.dp + insetBottom))
            }
        }
    }
}

// ───────────── TwoPane ─────────────

@Composable
fun ExpandedTwoPaneContent(
    track: ObjectData.Card.Music,
    state: MusicPlayerState,
    colors: PlayerColors,
    metrics: TwoPaneMetrics,
    queueAvailable: Boolean,
    favourite: Boolean,
    positionMs: Flow<Long>,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val insetBottom = with(density) { metrics.insets.bottom.toDp() }
    val pane = metrics.paneRect
    val paneWidth = with(density) { pane.width.toDp() }
    val paneHeight = with(density) { pane.height.toDp() }

    Box(modifier.fillMaxSize()) {
        PlayerTopBar(state, colors, metrics.insets, actions, Modifier.align(Alignment.TopCenter))

        // Левая половина занята обложкой хоста. Правая: группа по центру + «Далее» внизу.
        Box(
            modifier = Modifier
                .offset { IntOffset(pane.left.roundToInt(), pane.top.roundToInt()) }
                .size(paneWidth, paneHeight)
        ) {
            val reserve = if (queueAvailable) PlayerNextUpBarHeight + insetBottom else insetBottom
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = reserve),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrackHeader(track, favourite, colors, actions)
                ConnectedSeekBar(
                    positionMs = positionMs,
                    durationMs = state.durationMs,
                    onSeek = actions.onSeek,
                    colors = colors
                )
                PlayerControlsRow(track, state, colors, actions, compact = false)
            }
            if (queueAvailable) {
                NextUpBar(
                    onClick = actions.onOpenQueue,
                    colors = colors,
                    insetBottom = insetBottom,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

// ───────────── Fullscreen ─────────────

@Composable
fun ExpandedFullscreenContent(
    track: ObjectData.Card.Music,
    state: MusicPlayerState,
    colors: PlayerColors,
    insets: PlayerInsets,
    favourite: Boolean,
    controlsVisible: Boolean,
    positionMs: Flow<Long>,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val left = with(density) { insets.left.toDp() }
    val top = with(density) { insets.top.toDp() }
    val right = with(density) { insets.right.toDp() }
    val bottom = with(density) { insets.bottom.toDp() }

    // поверх видео всегда белое, независимо от темы
    val onVideo = remember(colors) {
        PlayerColors(
            background = colors.background,
            content = Color.White,
            contentVariant = Color.White.copy(alpha = 0.72f),
            accent = colors.accent,
            onAccent = colors.onAccent,
            selection = colors.selection,
        )
    }
    val shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f)

    // Без управления компонент удаляется целиком, поэтому касания уходят в обложку (тап, двойной тап).
    AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(200)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(96.dp + top)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(176.dp + bottom)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = left + 4.dp, end = right + 12.dp, top = top)
                    .height(PlayerTopBarHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = actions.onCollapse) {
                    Icon(
                        imageVector = ChevronForward,
                        contentDescription = stringResource(R.string.musicCollapse),
                        tint = Color.White,
                        modifier = Modifier.size(28.dp).rotate(90f)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.name,
                        style = MaterialTheme.typography.titleMedium.copy(shadow = shadow),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AuthorsLine(track, Color.White.copy(alpha = 0.78f), actions.onOpenArtist)
                }
                if (state.hasVideo) {
                    PlayerModeCapsule(
                        mode = state.displayMode,
                        onSelect = actions.onSelectMode,
                        colors = onVideo,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
                DownloadTrackButton(track, onVideo, actions)
                if (track.id.isLocalId()) {
                    FavouriteButton(favourite = favourite, onClick = actions.onToggleFavourite, colors = onVideo)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = left + 24.dp, end = right + 24.dp, bottom = bottom + 8.dp)
            ) {
                ConnectedSeekBar(
                    positionMs = positionMs,
                    durationMs = state.durationMs,
                    onSeek = actions.onSeek,
                    colors = onVideo
                )
                PlayerControlsRow(track, state, onVideo, actions, compact = true)
            }
        }
    }
}

// ───────────── общие куски ─────────────

@Composable
private fun PlayerTopBar(
    state: MusicPlayerState,
    colors: PlayerColors,
    insets: PlayerInsets,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val left = with(density) { insets.left.toDp() }
    val top = with(density) { insets.top.toDp() }
    val right = with(density) { insets.right.toDp() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = left + 4.dp, end = right + 4.dp, top = top)
            .height(PlayerTopBarHeight)
    ) {
        IconButton(onClick = actions.onCollapse, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(
                imageVector = ChevronForward,
                contentDescription = stringResource(R.string.musicCollapse),
                tint = colors.content,
                modifier = Modifier.size(28.dp).rotate(90f)
            )
        }
        if (state.hasVideo) {
            PlayerModeCapsule(
                mode = state.displayMode,
                onSelect = actions.onSelectMode,
                colors = colors,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
fun PlayerControlsRow(
    track: ObjectData.Card.Music,
    state: MusicPlayerState,
    colors: PlayerColors,
    actions: PlayerActions,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 72.dp else 88.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerToggleButton(
            icon = if (state.repeatOne) RepeatOneIco else RepeatIco,
            contentDescription = stringResource(
                if (state.repeatOne) R.string.musicRepeatOn else R.string.musicRepeatOff
            ),
            checked = state.repeatOne,
            onClick = actions.onToggleRepeat,
            colors = colors
        )
        TransportButton(
            icon = SkipPreviousFilledIco,
            contentDescription = stringResource(R.string.musicSkipPrevious),
            enabled = true, // «назад» перезапускает трек, если играет дольше 3 с
            nudgeDirection = -1,
            onClick = actions.onPrevious,
            colors = colors
        )
        PlayPauseButton(
            isPlaying = state.isPlaying,
            isBuffering = state.isBuffering,
            onClick = actions.onTogglePlay,
            colors = colors,
            size = if (compact) 64.dp else 80.dp
        )
        TransportButton(
            icon = SkipNextFilledIco,
            contentDescription = stringResource(R.string.musicSkipNext),
            enabled = state.hasNext,
            nudgeDirection = 1,
            onClick = actions.onNext,
            colors = colors
        )
        PlayerToggleButton(
            icon = LyricsIco,
            contentDescription = stringResource(R.string.musicLyrics),
            checked = actions.lyricsOpen,
            enabled = actions.lyricsOpen || !track.lyrics.isNullOrBlank(),
            onClick = actions.onOpenLyrics,
            colors = colors
        )
    }
}

@Composable
private fun TrackHeader(
    track: ObjectData.Card.Music,
    favourite: Boolean,
    colors: PlayerColors,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerHeaderHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // contentKey: смена трека анимируется, правка полей той же карточки (избранное) нет
        AnimatedContent(
            targetState = track,
            contentKey = { it.id },
            transitionSpec = {
                (fadeIn(tween(250, delayMillis = 80)) + slideInVertically(tween(300)) { it / 4 }) togetherWith
                        fadeOut(tween(120))
            },
            modifier = Modifier.weight(1f),
            label = "trackHeader"
        ) { t ->
            Column(verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(
                    MaterialTheme.spacing.extraSmall)) {
                    Text(
                        text = t.name.trim(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .basicMarquee()
                    )
                    Icon(
                        imageVector = ChevronForwardText,
                        contentDescription = null,
                        tint = colors.contentVariant,
                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                    )
                }
                AuthorsLine(t, colors.contentVariant, actions.onOpenArtist)
            }
        }
        DownloadTrackButton(track, colors, actions)
        // в избранное, как и везде, добавляются только сохранённые карточки
        if (track.id.isLocalId()) {
            FavouriteButton(favourite = favourite, onClick = actions.onToggleFavourite, colors = colors)
        }
    }
}

/** У трека, который уже на устройстве, кнопки нет. */
@Composable
private fun DownloadTrackButton(track: ObjectData.Card.Music, colors: PlayerColors, actions: PlayerActions) {
    val canBeDownloaded = remember(track.song, track.sourceLink) { track.canBeDownloaded }
    if (!canBeDownloaded) return
    PlayerToggleButton(
        icon = DownloadIco2,
        contentDescription = stringResource(R.string.download),
        checked = false,
        onClick = actions.onDownload,
        colors = colors
    )
}

/** Авторы одной строкой через запятую; каждый кликабелен и отдаёт СЫРУЮ строку (с %MB$..%MB$). */
@Composable
private fun AuthorsLine(
    track: ObjectData.Card.Music,
    color: Color,
    onOpenArtist: (String) -> Unit,
) {
    val raws = track.authors.ifEmpty { listOf(track.author) }.filter { it.isNotBlank() }
    val text = buildAnnotatedString {
        raws.forEachIndexed { index, raw ->
            if (index > 0) append(", ")
            withLink(
                LinkAnnotation.Clickable(
                    tag = raw,
                    styles = TextLinkStyles(pressedStyle = SpanStyle(textDecoration = TextDecoration.Underline))
                ) { onOpenArtist(raw) }
            ) {
                append(parseArtistRef(raw).name)
            }
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
