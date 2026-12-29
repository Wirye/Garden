package com.example.garden.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.artistNames
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.TracksPageContent
import com.example.garden.ui.utils.albumTypeNameId
import com.example.garden.ui.utils.displayImage
import com.example.garden.ui.utils.formatAuthors
import com.example.garden.ui.utils.rememberSavedCard
import com.example.garden.ui.utils.rememberWebPage
import com.example.garden.ui.utils.rememberWithKnownLinks
import com.example.garden.utils.isLocalId
import com.example.garden.utils.isUnavailable
import com.example.garden.utils.toLongId
import com.example.garden.viewmodel.AlbumPageState
import com.example.garden.viewmodel.MainViewModel
import com.example.garden.viewmodel.MusicPagesViewModel
import kotlinx.coroutines.launch

@Composable
fun AlbumPage(
    layer: Layer.AlbumPage,
    mainViewModel: MainViewModel,
    musicPagesViewModel: MusicPagesViewModel,
    closePage: () -> Unit,
    onOpenArtist: (ObjectData.Card.Artist) -> Unit,
    /** null: играть с первого трека, который можно проиграть */
    onPlay: (tracks: List<ObjectData.Card.Music>, startIndex: Int?) -> Unit,
    getPageActions: (ObjectData.Card) -> List<CardExtraAction>,
    getCardActions: (ObjectData.Card) -> List<CardExtraAction>
) {
    val coroutineScope = rememberCoroutineScope()

    val card = mainViewModel.rememberSavedCard(layer.card)
    // избранное на содержимое страницы не влияет, поэтому не должно её перезагружать
    val page = rememberWebPage(
        key = card.copy(favourite = false),
        initial = AlbumPageState(album = card)
    ) { refresh -> musicPagesViewModel.getAlbumPage(card, refresh) }
    val state = page.state
    val tracks = musicPagesViewModel.rememberWithKnownLinks(state.tracks)
    LaunchedEffect(state.tracks, state.isLoading) {
        if (!state.isLoading) musicPagesViewModel.findUnknownLinks(state.tracks)
    }

    val album = state.album
    val artist = state.artist
    TracksPageContent(
        title = album.name,
        subtitle = listOfNotNull(
            // пока страница артиста неизвестна, показываем хотя бы имя
            if (artist == null) album.artistNames().formatAuthors().ifEmpty { null } else null,
            stringResource(album.albumTypeNameId),
            album.year?.toString()
        ).reduce { text, part -> stringResource(R.string.textWithDot, text, part) },
        image = album.displayImage(),
        cards = tracks,
        isLoading = state.isLoading,
        isFailed = state.isFailed,
        isRefreshing = page.isRefreshing,
        onRefresh = page::refresh,
        isPlayEnabled = tracks.any { !it.isUnavailable },
        artist = artist,
        favourite = card.favourite.takeIf { card.id.isLocalId() },
        pageActions = getPageActions(card),
        getCardActions = getCardActions,
        onOpenArtist = onOpenArtist,
        onOpenCard = { index -> onPlay(tracks, index) },
        onPlay = { onPlay(tracks, null) },
        onFavourite = {
            coroutineScope.launch {
                mainViewModel.updateFavourite(card.id.toLongId(), !card.favourite)
            }
        },
        onClose = closePage
    )
}
