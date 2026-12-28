package com.example.garden.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.artistNames
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.TracksPageContent
import com.example.garden.ui.utils.albumTypeNameId
import com.example.garden.ui.utils.formatAuthors
import com.example.garden.ui.utils.rememberSavedCard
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
    getCardActions: (ObjectData.Card) -> List<CardExtraAction>
) {
    val coroutineScope = rememberCoroutineScope()

    val card = mainViewModel.rememberSavedCard(layer.card)
    // избранное на содержимое страницы не влияет, поэтому не должно её перезагружать
    val state by remember(card.copy(favourite = false)) { musicPagesViewModel.getAlbumPage(card) }
        .collectAsStateWithLifecycle(initialValue = AlbumPageState(album = card))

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
        image = album.image,
        cards = state.tracks,
        isLoading = state.isLoading,
        isPlayEnabled = state.tracks.any { !it.isUnavailable },
        artist = artist,
        favourite = card.favourite.takeIf { card.id.isLocalId() },
        pageActions = getCardActions(card),
        getCardActions = getCardActions,
        onOpenArtist = onOpenArtist,
        onOpenCard = { index -> onPlay(state.tracks, index) },
        onPlay = { onPlay(state.tracks, null) },
        onFavourite = {
            coroutineScope.launch {
                mainViewModel.updateFavourite(card.id.toLongId(), !card.favourite)
            }
        },
        onClose = closePage
    )
}
