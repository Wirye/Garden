package com.example.garden.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LayoutType
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.SizeType
import com.example.garden.musicplayer.artistNames
import com.example.garden.ui.components.Card
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.ShapesLoadingIndicator
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.getAspectRatio
import com.example.garden.utils.getElementType
import com.example.garden.utils.isUnavailable
import com.example.garden.utils.isWebId
import com.example.garden.viewmodel.MusicPagesViewModel

/** Все карточки карусели или списка со страницы артиста, порциями. */
@Composable
fun WatchAllPage(
    layer: Layer.WatchAll,
    musicPagesViewModel: MusicPagesViewModel,
    closePage: () -> Unit,
    onOpenCard: (ObjectData.Card) -> Unit,
    onEditCard: (ObjectData.Card) -> Unit,
    onDeleteCard: (String) -> Unit,
    getCardActions: (ObjectData.Card) -> List<CardExtraAction>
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

    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = layer.firstElementPosition)
    LaunchedEffect(gridState.firstVisibleItemIndex) {
        layer.firstElementPosition = gridState.firstVisibleItemIndex
    }

    val cards = remember(layer.source) { musicPagesViewModel.getWatchAll(layer.source) }.collectAsLazyPagingItems()

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(MaterialTheme.dimens.flatGridItemMinWidth),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .blockGestures(),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
        contentPadding = PaddingValues(
            top = MaterialTheme.spacing.screenHorizontal + topInset,
            bottom = MaterialTheme.spacing.extraLarge + bottomInset,
            start = (MaterialTheme.spacing.screenHorizontal / 2) + leftInset,
            end = (MaterialTheme.spacing.screenHorizontal / 2) + rightInset
        )
    ) {
        item(key = "topBar", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = MaterialTheme.spacing.screenHorizontal / 2,
                        vertical = MaterialTheme.spacing.small
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
            ) {
                CloseButton(onClick = closePage)
                Text(
                    text = layer.title.ifEmpty { stringResource(R.string.withoutName) },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        items(
            count = cards.itemCount,
            contentType = { "card" }
        ) { index ->
            val card = cards[index] ?: return@items
            val elementType = card.getElementType()
            val isEditable = card.isUserCreated && !card.id.isWebId()
            Card(
                modifier = Modifier.fillMaxWidth(),
                name = card.name,
                authors = card.artistNames(),
                isAnimeCard = card is ObjectData.Card.Anime,
                image = card.image,
                aspectRatio = elementType.getAspectRatio(),
                isCircleBanner = elementType == ElementType.ArtistCard,
                showName = true,
                showAuthor = true,
                namePosition = 1,
                cornerRadius = SizeType.SMALL,
                layoutType = LayoutType.FLAT_GRID_ITEM,
                isAuthorExists = elementType != ElementType.ArtistCard,
                isSupportEditing = isEditable,
                isSupportDeleting = isEditable,
                extraActions = getCardActions(card),
                isActive = !card.isUnavailable,
                onClick = { onOpenCard(card) },
                onEdit = { onEditCard(card) },
                onDelete = { onDeleteCard(card.id) }
            )
        }

        item(key = "state", span = { GridItemSpan(maxLineSpan) }) {
            val states = listOf(cards.loadState.refresh, cards.loadState.append)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(MaterialTheme.spacing.medium),
                contentAlignment = Alignment.Center
            ) {
                when {
                    states.any { it is LoadState.Loading } -> ShapesLoadingIndicator()

                    states.any { it is LoadState.Error } -> TextButton(onClick = { cards.retry() }) {
                        Text(text = stringResource(R.string.loadErrorRetry))
                    }

                    cards.itemCount == 0 -> Text(
                        text = stringResource(R.string.nothingIsHere),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
