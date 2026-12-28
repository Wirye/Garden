package com.example.garden.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.garden.R
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.ui.screens.rememberAccentColors
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.theme.windowInfo
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.isNull

/**
 * Общий макет альбома и плейлиста: обложка, название, кнопки и пронумерованный список.
 * На широком экране шапка стоит слева, а список прокручивается справа.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracksPageContent(
    title: String,
    subtitle: String,
    image: ImageData,
    cards: List<ObjectData.Card>,
    isLoading: Boolean,
    isFailed: Boolean = false,
    isRefreshing: Boolean = false,
    /** null, если на странице нет ничего из сети */
    onRefresh: (() -> Unit)? = null,
    isPlayEnabled: Boolean,
    artist: ObjectData.Card.Artist? = null,
    favourite: Boolean?,
    pageActions: List<CardExtraAction>,
    getCardActions: (ObjectData.Card) -> List<CardExtraAction>,
    onOpenArtist: (ObjectData.Card.Artist) -> Unit = {},
    onOpenCard: (index: Int) -> Unit,
    onPlay: () -> Unit,
    onFavourite: () -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current

    val topInsetPx = WindowInsets.safeDrawing.getTop(density)
    val rightInsetPx = WindowInsets.safeDrawing.getRight(density, LocalLayoutDirection.current)
    val leftInsetPx = WindowInsets.safeDrawing.getLeft(density, LocalLayoutDirection.current)
    val bottomInsetPx = WindowInsets.safeDrawing.getBottom(density)

    val topInset = with(density) { topInsetPx.toDp() }
    val rightInset = with(density) { rightInsetPx.toDp() }
    val leftInset = with(density) { leftInsetPx.toDp() }
    val bottomInset = with(density) { bottomInsetPx.toDp() }

    val start = MaterialTheme.spacing.screenHorizontal + leftInset
    val end = MaterialTheme.spacing.screenHorizontal + rightInset
    val top = MaterialTheme.spacing.screenHorizontal + topInset
    val bottom = MaterialTheme.spacing.extraLarge + bottomInset

    val window = MaterialTheme.windowInfo
    val isTwoPane = window.widthDp > window.heightDp &&
            window.widthDp >= MaterialTheme.dimens.pageHeaderPaneMaxWidth * 2

    val cover = image.takeIf { !it.isNull() } ?: cards.firstOrNull { !it.image.isNull() }?.image ?: image
    val accents = rememberAccentColors(cover)
    val firstBlob by animateColorAsState(accents.getOrNull(0) ?: MaterialTheme.colorScheme.primary)
    val secondBlob by animateColorAsState(accents.getOrNull(1) ?: MaterialTheme.colorScheme.tertiary)

    val header: @Composable (Modifier) -> Unit = { modifier ->
        Header(
            modifier = modifier,
            title = title,
            subtitle = subtitle,
            image = image,
            images = cards.map { it.image },
            isPlayEnabled = isPlayEnabled,
            artist = artist,
            favourite = favourite,
            onOpenArtist = onOpenArtist,
            onPlay = onPlay,
            onFavourite = onFavourite
        )
    }

    val pullState = rememberPullToRefreshState()
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val list: @Composable (Modifier, PaddingValues, showHeader: Boolean) -> Unit = { modifier, padding, showHeader ->
        LazyColumn(
            state = listState,
            modifier = modifier,
            contentPadding = padding
        ) {
            if (showHeader) {
                item(key = "header") {
                    header(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = MaterialTheme.spacing.medium)
                    )
                }
            }

            itemsIndexed(
                items = cards,
                key = { index, _ -> index },
                contentType = { _, _ -> "track" }
            ) { index, card ->
                TrackRow(
                    card = card,
                    number = index + 1,
                    extraActions = getCardActions(card),
                    onClick = { onOpenCard(index) }
                )
            }

            item(key = "footer") {
                Footer(cards = cards, isLoading = isLoading)
                if (isFailed && !isLoading && onRefresh != null) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(enabled = !isRefreshing, onClick = onRefresh) {
                            Text(text = stringResource(R.string.loadErrorRetry))
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .blockGestures()
            .pullToRefresh(
                isRefreshing = isRefreshing,
                state = pullState,
                enabled = onRefresh != null,
                onRefresh = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onRefresh?.invoke()
                }
            )
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(firstBlob.copy(alpha = 0.35f), firstBlob.copy(alpha = 0f)),
                        center = Offset(size.width * 0.1f, size.height * 0.05f),
                        radius = size.maxDimension * 0.6f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(secondBlob.copy(alpha = 0.25f), secondBlob.copy(alpha = 0f)),
                        center = Offset(size.width * 0.95f, size.height * 0.4f),
                        radius = size.maxDimension * 0.5f
                    )
                )
            }
    ) {
        val topBarHeight = MaterialTheme.dimens.minButtonHeight + MaterialTheme.spacing.medium
        if (isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = start),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.large)
            ) {
                header(
                    Modifier
                        .width(MaterialTheme.dimens.pageHeaderPaneMaxWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(top = top + topBarHeight, bottom = bottom)
                )
                list(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    PaddingValues(top = top + topBarHeight, bottom = bottom, end = end),
                    false
                )
            }
        } else {
            list(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = MaterialTheme.dimens.pageContentMaxWidth)
                    .fillMaxSize(),
                PaddingValues(start = start, end = end, top = top + topBarHeight, bottom = bottom),
                true
            )
        }

        if (onRefresh != null) {
            ShapesPullToRefreshIndicator(
                state = pullState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topInset)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = top, start = start, end = end)
        ) {
            CloseButton(onClick = onClose)
            PageActionsMenu(
                actions = pageActions,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun Header(
    modifier: Modifier,
    title: String,
    subtitle: String,
    image: ImageData,
    images: List<ImageData>,
    isPlayEnabled: Boolean,
    artist: ObjectData.Card.Artist?,
    favourite: Boolean?,
    onOpenArtist: (ObjectData.Card.Artist) -> Unit,
    onPlay: () -> Unit,
    onFavourite: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
    ) {
        CoverMosaic(
            image = image,
            images = images,
            modifier = Modifier
                .width(MaterialTheme.dimens.pageCoverSize)
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.large)
        )

        Text(
            text = title.ifEmpty { stringResource(R.string.withoutName) },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        if (artist != null) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onOpenArtist(artist)
                    }
                    .padding(MaterialTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
            ) {
                AppAsyncImage(
                    imageData = artist.image,
                    modifier = Modifier
                        .size(MaterialTheme.dimens.avatarSize)
                        .clip(CircleShape)
                )
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        PlayAndFavouriteButtons(
            modifier = Modifier.widthIn(max = MaterialTheme.dimens.pageHeaderPaneMaxWidth),
            isPlayEnabled = isPlayEnabled,
            favourite = favourite,
            onPlay = onPlay,
            onFavourite = onFavourite
        )
    }
}

/** Количество треков и общее время. Время показывается, только если известно у всех. */
@Composable
private fun Footer(cards: List<ObjectData.Card>, isLoading: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MaterialTheme.spacing.medium),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoading && cards.isEmpty() -> ShapesLoadingIndicator()

            cards.isEmpty() -> Text(
                text = stringResource(R.string.nothingIsHere),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            )

            else -> {
                val tracks = cards.filterIsInstance<ObjectData.Card.Music>()
                val count = if (tracks.size == cards.size) {
                    pluralStringResource(R.plurals.tracksCount, cards.size, cards.size)
                } else {
                    pluralStringResource(R.plurals.cardsCount, cards.size, cards.size)
                }
                val durations = tracks.mapNotNull { track -> track.durationMs?.takeIf { it > 0 } }
                val text = if (durations.isNotEmpty() && durations.size == cards.size) {
                    stringResource(R.string.textWithDot, count, durationText(durations.sum()))
                } else count

                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun durationText(durationMs: Long): String {
    val totalMinutes = ((durationMs + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return listOfNotNull(
        if (hours > 0) pluralStringResource(R.plurals.hoursCount, hours, hours) else null,
        if (minutes > 0) pluralStringResource(R.plurals.minutesCount, minutes, minutes) else null
    ).joinToString(" ")
}
