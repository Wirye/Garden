package com.example.garden.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.database.entities.CardSize
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LayoutType
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.SizeType
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.ui.components.AppAsyncImage
import com.example.garden.ui.components.Card
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.PageActionsMenu
import com.example.garden.ui.components.PlayAndFavouriteButtons
import com.example.garden.ui.components.SectionHeader
import com.example.garden.ui.components.ShapesLoadingIndicator
import com.example.garden.ui.components.ShapesPullToRefreshIndicator
import com.example.garden.ui.components.TrackRow
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.theme.windowInfo
import com.example.garden.ui.theme.windowSizeClass
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.rememberSavedCard
import com.example.garden.ui.utils.rememberWebPage
import com.example.garden.ui.utils.rememberWithKnownLinks
import com.example.garden.ui.utils.toDp
import com.example.garden.utils.isLocalId
import com.example.garden.utils.isUnavailable
import com.example.garden.utils.toLongId
import com.example.garden.viewmodel.ArtistPageState
import com.example.garden.viewmodel.MainViewModel
import com.example.garden.viewmodel.MusicPagesViewModel
import com.example.garden.viewmodel.WatchAllSource
import kotlinx.coroutines.launch

private const val TOP_TRACKS_ON_PAGE = 5
private const val ALBUMS_ON_PAGE = 20

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistPage(
    layer: Layer.ArtistPage,
    mainViewModel: MainViewModel,
    musicPagesViewModel: MusicPagesViewModel,
    closePage: () -> Unit,
    onOpenCard: (ObjectData.Card) -> Unit,
    onPlay: (List<ObjectData.Card.Music>) -> Unit,
    onRadio: (ArtistRef) -> Unit,
    onWatchAll: (title: String, WatchAllSource) -> Unit,
    getPageActions: (ObjectData.Card) -> List<CardExtraAction>,
    getCardActions: (ObjectData.Card) -> List<CardExtraAction>
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val topInsetPx = WindowInsets.safeDrawing.getTop(density)
    val rightInsetPx = WindowInsets.safeDrawing.getRight(density, LocalLayoutDirection.current)
    val leftInsetPx = WindowInsets.safeDrawing.getLeft(density, LocalLayoutDirection.current)
    val bottomInsetPx = WindowInsets.safeDrawing.getBottom(density)

    val topInset = with(density) { topInsetPx.toDp() }
    val rightInset = with(density) { rightInsetPx.toDp() }
    val leftInset = with(density) { leftInsetPx.toDp() }
    val bottomInset = with(density) { bottomInsetPx.toDp() }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = layer.firstElementPosition)
    LaunchedEffect(listState.firstVisibleItemIndex) {
        layer.firstElementPosition = listState.firstVisibleItemIndex
    }

    val card = mainViewModel.rememberSavedCard(layer.card)
    // избранное на содержимое страницы не влияет, поэтому не должно её перезагружать
    val page = rememberWebPage(
        key = card.copy(favourite = false),
        initial = ArtistPageState(image = card.image)
    ) { refresh -> musicPagesViewModel.getArtistPage(card, refresh) }
    val state = page.state
    val tracks = musicPagesViewModel.rememberWithKnownLinks(state.tracks)
    val pullState = rememberPullToRefreshState()

    val start = MaterialTheme.spacing.screenHorizontal + leftInset
    val end = MaterialTheme.spacing.screenHorizontal + rightInset
    val sectionModifier = Modifier.padding(start = start, end = end)
    val artistName = card.name.ifEmpty { stringResource(R.string.withoutName) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .blockGestures()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .pullToRefresh(
                    isRefreshing = page.isRefreshing,
                    state = pullState,
                    onRefresh = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        page.refresh()
                    }
                ),
            contentPadding = PaddingValues(bottom = bottomInset + MaterialTheme.spacing.extraLarge)
        ) {
            item(key = "header") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AppAsyncImage(
                        imageData = state.image,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(
                                minOf(
                                    MaterialTheme.windowInfo.widthDp,
                                    MaterialTheme.windowInfo.heightDp / 2,
                                    MaterialTheme.dimens.artistPhotoMaxHeight
                                ) + topInset
                            )
                    )

                    val background = MaterialTheme.colorScheme.background
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to background.copy(alpha = 0.3f),
                                    0.4f to background.copy(alpha = 0f),
                                    1f to background
                                )
                            )
                    )

                    Text(
                        text = artistName,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = start, end = end)
                    )
                }
            }

            item(key = "buttons") {
                PlayAndFavouriteButtons(
                    modifier = sectionModifier
                        .padding(vertical = MaterialTheme.spacing.medium)
                        .widthIn(max = MaterialTheme.dimens.pageHeaderPaneMaxWidth),
                    isPlayEnabled = tracks.any { !it.isUnavailable },
                    favourite = card.favourite.takeIf { card.id.isLocalId() },
                    onPlay = { onPlay(tracks) },
                    onFavourite = {
                        coroutineScope.launch {
                            mainViewModel.updateFavourite(card.id.toLongId(), !card.favourite)
                        }
                    },
                    onRadio = { onRadio(ArtistRef(card.name, state.mbid)) }
                )
            }

            if (tracks.isNotEmpty()) {
                item(key = "tracksTitle") {
                    val title = stringResource(R.string.topTracks)
                    SectionHeader(
                        title = title,
                        modifier = sectionModifier,
                        onWatchAll = { onWatchAll(title, WatchAllSource.ArtistTracks(card.name, state.mbid)) }
                    )
                }

                itemsIndexed(
                    items = tracks.take(TOP_TRACKS_ON_PAGE),
                    key = { index, _ -> "track_$index" },
                    contentType = { _, _ -> "track" }
                ) { _, track ->
                    TrackRow(
                        card = track,
                        modifier = Modifier.padding(
                            // отступ внутри строки уже есть: обложка встаёт вровень с заголовком
                            start = start - MaterialTheme.spacing.small,
                            end = end - MaterialTheme.spacing.small
                        ),
                        showImage = true,
                        extraActions = getCardActions(track),
                        onClick = { onOpenCard(track) }
                    )
                }
            }

            albums(
                key = "albums",
                titleId = R.string.searchAlbums,
                albums = state.albums,
                padding = PaddingValues(start = start, end = end),
                onWatchAll = {
                    onWatchAll(it, WatchAllSource.ArtistAlbums(card.name, state.mbid, singles = false))
                },
                onOpenCard = onOpenCard,
                getCardActions = getCardActions
            )

            albums(
                key = "singles",
                titleId = R.string.singlesAndEp,
                albums = state.singles,
                padding = PaddingValues(start = start, end = end),
                onWatchAll = {
                    onWatchAll(it, WatchAllSource.ArtistAlbums(card.name, state.mbid, singles = true))
                },
                onOpenCard = onOpenCard,
                getCardActions = getCardActions
            )

            if (state.isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = MaterialTheme.spacing.extraLarge),
                        contentAlignment = Alignment.Center
                    ) { ShapesLoadingIndicator() }
                }
            } else if (state.isFailed) {
                item(key = "failed") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = MaterialTheme.spacing.extraLarge),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(enabled = !page.isRefreshing, onClick = { page.refresh() }) {
                            Text(text = stringResource(R.string.loadErrorRetry))
                        }
                    }
                }
            } else if (tracks.isEmpty() && state.albums.isEmpty() && state.singles.isEmpty()) {
                item(key = "nothingIsHere") {
                    Text(
                        text = stringResource(R.string.nothingIsHere),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = MaterialTheme.spacing.extraLarge)
                    )
                }
            }
        }

        ShapesPullToRefreshIndicator(
            state = pullState,
            isRefreshing = page.isRefreshing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = MaterialTheme.spacing.screenHorizontal + topInset,
                    start = start,
                    end = end
                )
        ) {
            CloseButton(onClick = closePage)
            PageActionsMenu(
                actions = getPageActions(card),
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

private fun LazyListScope.albums(
    key: String,
    titleId: Int,
    albums: List<ObjectData.Card.Album>,
    padding: PaddingValues,
    onWatchAll: (title: String) -> Unit,
    onOpenCard: (ObjectData.Card) -> Unit,
    getCardActions: (ObjectData.Card) -> List<CardExtraAction>
) {
    if (albums.isEmpty()) return

    item(key = key) {
        val title = stringResource(titleId)
        Column(modifier = Modifier.padding(top = MaterialTheme.spacing.large)) {
            SectionHeader(
                title = title,
                modifier = Modifier.padding(padding),
                onWatchAll = { onWatchAll(title) }
            )

            val specs = CardSize.MEDIUM.toDp(
                cardType = ElementType.AlbumCard,
                maxCardWidth = MaterialTheme.windowInfo.widthDp - MaterialTheme.spacing.screenHorizontal * 2,
                windowWidthSizeClass = MaterialTheme.windowSizeClass.widthSizeClass
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
                contentPadding = padding
            ) {
                items(albums.take(ALBUMS_ON_PAGE)) { album ->
                    Card(
                        modifier = Modifier.width(specs.width),
                        aspectRatio = specs.aspectRatio,
                        showName = true,
                        showAuthor = true,
                        namePosition = 0,
                        name = album.name,
                        // автор и так известен: вместо него год выхода
                        authors = listOf(album.year?.toString().orEmpty()),
                        isAuthorExists = album.year != null,
                        isAnimeCard = false,
                        image = album.image,
                        cornerRadius = SizeType.SMALL,
                        layoutType = LayoutType.DEFAULT,
                        isSupportEditing = false,
                        isSupportDeleting = false,
                        extraActions = getCardActions(album),
                        onClick = { onOpenCard(album) },
                        onEdit = {},
                        onDelete = {}
                    )
                }
            }
        }
    }
}
