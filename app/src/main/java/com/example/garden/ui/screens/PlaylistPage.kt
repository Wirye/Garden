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
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.TracksPageContent
import com.example.garden.ui.utils.rememberSavedCard
import com.example.garden.utils.isLocalId
import com.example.garden.utils.isUnavailable
import com.example.garden.utils.toLongId
import com.example.garden.viewmodel.MainViewModel
import com.example.garden.viewmodel.MusicPagesViewModel
import com.example.garden.viewmodel.PlaylistPageState
import kotlinx.coroutines.launch

@Composable
fun PlaylistPage(
    layer: Layer.PlaylistPage,
    mainViewModel: MainViewModel,
    musicPagesViewModel: MusicPagesViewModel,
    closePage: () -> Unit,
    onOpenCard: (ObjectData.Card) -> Unit,
    /** null: играть с первого трека, который можно проиграть */
    onPlay: (tracks: List<ObjectData.Card.Music>, startIndex: Int?) -> Unit,
    getPageActions: (ObjectData.Card) -> List<CardExtraAction>,
    getCardActions: (ObjectData.Card) -> List<CardExtraAction>
) {
    val coroutineScope = rememberCoroutineScope()

    val card = mainViewModel.rememberSavedCard(layer.card)
    // избранное на содержимое страницы не влияет, поэтому не должно её перезагружать
    val state by remember(card.copy(favourite = false)) { musicPagesViewModel.getPlaylistPage(card) }
        .collectAsStateWithLifecycle(initialValue = PlaylistPageState())

    val tracks = state.cards.filterIsInstance<ObjectData.Card.Music>()
    TracksPageContent(
        title = card.name,
        subtitle = stringResource(R.string.playlist),
        image = card.image,
        cards = state.cards,
        isLoading = state.isLoading,
        isPlayEnabled = tracks.any { !it.isUnavailable },
        favourite = card.favourite.takeIf { card.id.isLocalId() },
        pageActions = getPageActions(card),
        getCardActions = getCardActions,
        onOpenCard = { index ->
            val clicked = state.cards[index]
            if (clicked is ObjectData.Card.Music) onPlay(tracks, tracks.indexOf(clicked)) else onOpenCard(clicked)
        },
        onPlay = { onPlay(tracks, null) },
        onFavourite = {
            coroutineScope.launch {
                mainViewModel.updateFavourite(card.id.toLongId(), !card.favourite)
            }
        },
        onClose = closePage
    )
}
