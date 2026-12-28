package com.example.garden.ui.screens

import android.os.Parcelable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.visible
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.Layer
import com.example.garden.LocalCustomColors
import com.example.garden.MangaDexClient
import com.example.garden.R
import com.example.garden.ResultKeys
import com.example.garden.database.entities.CardSize
import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.GenreAge
import com.example.garden.database.entities.GenreEpisodes
import com.example.garden.database.entities.GenreSezon
import com.example.garden.database.entities.GenreYear
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.YearSezon
import com.example.garden.repository.downloads.downloadableVariants
import com.example.garden.ui.components.AppAsyncImage
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.CardPreview
import com.example.garden.ui.components.CardWatchedProgressLine
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.DownloadMenu
import com.example.garden.ui.components.DropDownMenuWithBlur
import com.example.garden.ui.components.HelpDialog
import com.example.garden.ui.components.PopupMenuItem
import com.example.garden.ui.components.ShapesLoadingIndicator
import com.example.garden.ui.components.ShapesPullToRefreshIndicator
import com.example.garden.ui.components.icons.CheckIco
import com.example.garden.ui.components.icons.CloseIco
import com.example.garden.ui.components.icons.MoreVertIco
import com.example.garden.ui.components.icons.PlayArrowFilledIco
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.components.icons.StarIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.theme.windowInfo
import com.example.garden.ui.theme.windowSizeClass
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.clearFocus
import com.example.garden.ui.utils.formatAuthors
import com.example.garden.ui.utils.getCardWidth
import com.example.garden.ui.utils.getLargeCardWidth
import com.example.garden.ui.utils.isNull
import com.example.garden.ui.utils.rememberSavedCard
import com.example.garden.ui.utils.toDp
import com.example.garden.utils.getAllChapters
import com.example.garden.utils.isLocalId
import com.example.garden.utils.search.searchInList
import com.example.garden.utils.toChapterInfos
import com.example.garden.utils.toLongId
import com.example.garden.utils.toMangaCard
import com.example.garden.viewmodel.MainViewModel
import com.example.garden.viewmodel.ObjectLinksViewModel
import com.example.garden.viewmodel.ResultSenderViewModel
import com.github.wirye.mangaDexKt.model.Chapter
import com.github.wirye.mangaDexKt.model.Manga
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.parcelize.Parcelize

private const val MangaHeaderItemsCount = 3
private const val MangaMaxColumns = 6
private const val MaxWebRelated = 12

@Parcelize
enum class MangaPageUiState : Parcelable {
    Chapters, Linked
}

private sealed interface MangaLoad<out T> {
    data object Loading : MangaLoad<Nothing>
    data class Loaded<T>(val items: List<T>) : MangaLoad<T>
    data object Failed : MangaLoad<Nothing>
}

@Composable
fun MangaPage(
    layer: Layer.MangaPage,
    mainViewModel: MainViewModel,
    resultSenderViewModel: ResultSenderViewModel,
    objectLinksViewModel: ObjectLinksViewModel,
    closePage: () -> Unit,
    /** (карточка, главы, с какой главы начать, ключ результата закрытия читалки) */
    onOpenChapter: (ObjectData.Card.Manga, List<ChapterInfo>, Int?, String) -> Unit,
    onOpenCard: (ObjectData.Card.Manga) -> Unit = {},
    getPageActions: (ObjectData.Card) -> List<CardExtraAction>,
    onDownloadChapter: (ObjectData.Card.Manga, ChapterInfo) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val coroutineScope = rememberCoroutineScope()
    val tick = { haptic.performHapticFeedback(HapticFeedbackType.ContextClick) }

    val topInset = with(density) { WindowInsets.safeDrawing.getTop(density).toDp() }
    val rightInset = with(density) { WindowInsets.safeDrawing.getRight(density, layoutDirection).toDp() }
    val leftInset = with(density) { WindowInsets.safeDrawing.getLeft(density, layoutDirection).toDp() }
    val bottomInset = with(density) { WindowInsets.safeDrawing.getBottom(density).toDp() }

    var updater by remember { mutableStateOf(false) }
    var isInfoRefreshing by remember { mutableStateOf(false) }
    var isContentRefreshing by remember { mutableStateOf(false) }
    val isRefreshing = isInfoRefreshing || isContentRefreshing

    // ── после закрытия читалки перечитываем прогресс ──
    var readerClosedKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        resultSenderViewModel.results.collect { (key, _) ->
            if (key == readerClosedKey) updater = !updater
        }
    }

    // ── карточка: сохранённая — из БД, web — из layer ──
    val savedCard = mainViewModel.rememberSavedCard(layer.card)
    val localId = savedCard.id.takeIf { it.isLocalId() }?.toLongId()?.takeIf { it > 0L }
    val entityFlow: Flow<ObjectEntity?> = remember(localId) {
        localId?.let { mainViewModel.getObjectByIdAsFlow(it) } ?: flowOf(null)
    }
    val entity by entityFlow.collectAsStateWithLifecycle(initialValue = null)
    val localCard = entity?.let { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card.Manga }
    val card: ObjectData.Card.Manga? = if (localId != null) localCard else layer.card

    if (card == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ShapesLoadingIndicator() }
        return
    }

    val isSaved = localId != null
    val mangaDexId = card.mangadexCardId ?: card.externalId

    // страница открыта: проверяем, нет ли этой манги на MangaDex
    LaunchedEffect(card.id) { mainViewModel.matchCard(card) }

    val pageActions = getPageActions(card)

    // ── информация о тайтле с MangaDex ──
    var remoteManga by remember(mangaDexId) { mutableStateOf<Manga?>(null) }
    var webRelated by remember(mangaDexId) {
        mutableStateOf<MangaLoad<ObjectData.Card.Manga>>(
            if (mangaDexId == null) MangaLoad.Loaded(emptyList()) else MangaLoad.Loading
        )
    }

    LaunchedEffect(mangaDexId, updater) {
        try {
            if (mangaDexId == null) return@LaunchedEffect
            runCatching { withTimeout(10.seconds) { MangaDexClient.manga.getManga(mangaDexId) } }
                .getOrElse { Result.failure(it) }
                .onSuccess { remoteManga = it }
                .onFailure { if (webRelated is MangaLoad.Loading) webRelated = MangaLoad.Loaded(emptyList()) }
        } finally {
            isInfoRefreshing = false
        }
    }

    // связанные тайтлы MangaDex (сиквелы, приквелы, спин-оффы…)
    LaunchedEffect(remoteManga) {
        val manga = remoteManga ?: return@LaunchedEffect
        val ids = manga.relationships
            .filter { it.type == "manga" && it.id != manga.id }
            .map { it.id }
            .distinct()
            .take(MaxWebRelated)
        val cards = coroutineScope {
            ids.mapIndexed { index, relatedId ->
                async { MangaDexClient.manga.getManga(relatedId).getOrNull()?.toMangaCard(index) }
            }.awaitAll().filterNotNull()
        }
        webRelated = MangaLoad.Loaded(cards)
    }

    // Для сохранённой карточки показываем её данные, для web — свежие с MangaDex
    val remoteCard = remember(remoteManga) { remoteManga?.toMangaCard() }
    val shown: ObjectData.Card.Manga =
        if (isSaved) card.copy(
            // своё главнее, а пустое берём с MangaDex
            image = if (card.image.isNull()) remoteCard?.image ?: card.image else card.image,
            description = card.description.ifBlank { remoteCard?.description.orEmpty() },
            author = card.author.ifBlank { remoteCard?.author.orEmpty() },
            genre = card.genre.ifEmpty { remoteCard?.genre.orEmpty() }
        )
        else remoteCard?.copy(id = card.id, position = card.position) ?: card

    // ── главы ──
    var webChapters by remember(mangaDexId) {
        mutableStateOf<MangaLoad<Chapter>>(if (mangaDexId == null) MangaLoad.Loaded(emptyList()) else MangaLoad.Loading)
    }
    LaunchedEffect(mangaDexId, updater) {
        try {
            if (mangaDexId == null) return@LaunchedEffect
            val result = runCatching { withTimeout(30.seconds) { MangaDexClient.getAllChapters(mangaDexId) } }
                .getOrElse { Result.failure(it) }
            result
                .onSuccess { webChapters = MangaLoad.Loaded(it) }
                // при неудачном обновлении не затираем уже загруженный список
                .onFailure { if (webChapters !is MangaLoad.Loaded) webChapters = MangaLoad.Failed }
        } finally {
            isContentRefreshing = false
        }
    }

    val localChapters = card.chaptersList
    val chapters: MangaLoad<ChapterInfo> = remember(webChapters, localChapters, mangaDexId) {
        when (val web = webChapters) {
            MangaLoad.Loading -> MangaLoad.Loading
            MangaLoad.Failed -> MangaLoad.Loaded(localChapters.filter { it.pages.isNotEmpty() }.sortedBy { it.position })
            is MangaLoad.Loaded ->
                if (mangaDexId == null) MangaLoad.Loaded(localChapters.sortedBy { it.position })
                else MangaLoad.Loaded(web.items.toChapterInfos(localChapters))
        }
    }
    // на странице — от новых к старым, как у аниме
    val shownChapters = (chapters as? MangaLoad.Loaded)?.items?.asReversed().orEmpty()
    val continueWith = remember(chapters) { (chapters as? MangaLoad.Loaded)?.items?.continueTarget() }

    // ── избранное: только для сохранённых карточек ──
    var isFavourite by remember(localCard?.favourite) { mutableStateOf(localCard?.favourite == true) }
    val onFavourite: () -> Unit = {
        if (localId != null) {
            isFavourite = !isFavourite
            val newValue = isFavourite
            coroutineScope.launch { mainViewModel.updateFavourite(localId, newValue) }
        }
    }

    // ── связанные ──
    val relatedFlow: Flow<List<ObjectEntity>> = remember(localId) {
        localId?.let { objectLinksViewModel.getRelatedObjects(it) } ?: flowOf(emptyList())
    }
    val localRelated = relatedFlow.collectAsStateWithLifecycle(emptyList()).value
        .mapNotNull { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card.Manga }

    val finalGroups = remember(localRelated, webRelated, card.id, mangaDexId) {
        val localMdIds = localRelated.mapNotNull { it.mangadexCardId }.toSet()
        val web = (webRelated as? MangaLoad.Loaded)?.items.orEmpty()
            .filter { it.mangadexCardId !in localMdIds }
        (localRelated + web).filter {
            it.id != card.id && (mangaDexId == null || it.mangadexCardId != mangaDexId)
        }
    }

    var uiState by remember(layer) { mutableStateOf(layer.uiState) }
    var isSearching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var isAboutOpened by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val pullState = rememberPullToRefreshState()
    val searchFocus = remember { FocusRequester() }

    val width = MaterialTheme.windowInfo.widthDp
    val spacing = MaterialTheme.spacing.medium
    val horizontal = MaterialTheme.spacing.screenHorizontal
    val windowWidthClass = MaterialTheme.windowSizeClass.widthSizeClass
    val windowHeightClass = MaterialTheme.windowSizeClass.heightSizeClass
    val minInputWidth = 200.dp
    val maxInputWidth = 400.dp

    val bannerWidth = remember(windowWidthClass, windowHeightClass, spacing, width) {
        if (width - windowWidthClass.getLargeCardWidth(width) - spacing - minInputWidth >= 0.dp &&
            windowWidthClass != WindowWidthSizeClass.Compact &&
            windowHeightClass != WindowHeightSizeClass.Compact
        ) {
            windowWidthClass.getLargeCardWidth(width)
        } else if (width - CardSize.MEDIUM.getCardWidth(windowWidthClass.getLargeCardWidth(width)) - spacing - minInputWidth >= 0.dp) {
            CardSize.MEDIUM.getCardWidth(windowWidthClass.getLargeCardWidth(width))
        } else {
            CardSize.SMALL.getCardWidth(windowWidthClass.getLargeCardWidth(width))
        }
    }
    val isBannerSingle = remember(bannerWidth, spacing, width) { width - bannerWidth - spacing - minInputWidth < 0.dp }
    val bannerHeight = bannerWidth * 1.5f
    val contentWidth = width - horizontal * 2 - leftInset - rightInset

    // один стиль отображения — список
    val itemWidth = CardSize.MEDIUM.toDp(
        maxCardWidth = contentWidth,
        cardType = ElementType.MangaCard,
        windowWidthSizeClass = windowWidthClass
    ).width.coerceAtMost(contentWidth)
    val columns = ((contentWidth + spacing) / (itemWidth + spacing)).toInt().coerceIn(1, MangaMaxColumns)

    val visibleGroups = remember(finalGroups, query, uiState) {
        if (uiState != MangaPageUiState.Linked || query.isBlank()) finalGroups
        else {
            val names = searchInList(finalGroups.map { it.name }, query, 70).toSet()
            finalGroups.filter { it.name in names }
        }
    }

    val accents = rememberAccentColors(shown.image)
    val firstBlob by animateColorAsState(accents.getOrNull(0) ?: MaterialTheme.colorScheme.primary)
    val secondBlob by animateColorAsState(accents.getOrNull(1) ?: MaterialTheme.colorScheme.tertiary)

    LaunchedEffect(isSearching) { if (isSearching) searchFocus.requestFocus() }

    LaunchedEffect(query) {
        if (uiState != MangaPageUiState.Chapters || query.isBlank()) return@LaunchedEffect
        val index = shownChapters.indexOfFirst { it.number == query || it.position.toString() == query }
        if (index >= 0) gridState.animateScrollToItem(MangaHeaderItemsCount + index)
    }

    fun openChapter(position: Int?) {
        val loaded = chapters as? MangaLoad.Loaded ?: return
        if (loaded.items.isEmpty()) return
        val key = ResultKeys.getEpisodesPlayerClosedKey()
        readerClosedKey = key
        onOpenChapter(shown.copy(id = card.id), loaded.items, position, key)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .blockGestures()
            .clearFocus(focusManager)
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            listOf(firstBlob.copy(alpha = 0.35f), Color.Transparent),
                            center = Offset(size.width * 0.1f, size.height * 0.05f),
                            radius = size.maxDimension * 0.6f
                        )
                    )
                    drawRect(
                        Brush.radialGradient(
                            listOf(secondBlob.copy(alpha = 0.25f), Color.Transparent),
                            center = Offset(size.width * 0.95f, size.height * 0.4f),
                            radius = size.maxDimension * 0.5f
                        )
                    )
                }
        )

        val banner: @Composable () -> Unit = {
            AppAsyncImage(
                imageData = shown.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(bannerWidth)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.large)
            )
        }

        val info: @Composable (modifier: Modifier, genreModifier: Modifier) -> Unit = { modifier, genreModifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
                Column {
                    Text(
                        text = shown.name.ifEmpty { stringResource(R.string.withoutName) },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(shown.author).formatAuthors()
                            .ifEmpty { stringResource(R.string.authorIsUnknown) },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val chips = shown.genre
                if (chips.isNotEmpty()) {
                    FlowRow(
                        modifier = genreModifier.heightIn(min = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                        maxLines = 2
                    ) {
                        chips.forEach { genre ->
                            val color = Color(genre.colorHex.toColorInt())
                            val text = when (genre) {
                                is GenreAge -> (genre.age ?: 0).toString() + "+"
                                is GenreYear -> (genre.year ?: 2026).toString()
                                is GenreSezon -> stringResource((genre.sezon ?: YearSezon.WINTER).displayNameId)
                                is GenreEpisodes -> ((chapters as? MangaLoad.Loaded)?.items?.size ?: 0).toString()
                                else -> stringResource(genre.displayNameId)
                            }
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelLarge,
                                color = color,
                                maxLines = 1,
                                modifier = Modifier
                                    .border(MaterialTheme.dimens.strokeThin, color, MaterialTheme.shapes.small)
                                    .padding(
                                        horizontal = MaterialTheme.spacing.medium,
                                        vertical = MaterialTheme.spacing.small
                                    )
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isStart = continueWith?.second ?: true
                    Button(
                        onClick = {
                            tick()
                            continueWith?.let { openChapter(it.first) }
                        },
                        enabled = continueWith != null,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isStart) MaterialTheme.colorScheme.surfaceVariant.copy(0.38f)
                            else LocalCustomColors.current.closeButton,
                            contentColor = if (isStart) MaterialTheme.colorScheme.onSurfaceVariant
                            else LocalCustomColors.current.onCloseButton
                        )
                    ) {
                        Icon(
                            imageVector = PlayArrowFilledIco,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize)
                        )
                        Text(
                            text = stringResource(if (isStart) R.string.startReading else R.string.continueReading),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = ButtonDefaults.IconSpacing)
                        )
                    }

                    FilledTonalIconButton(
                        onClick = {
                            tick()
                            onFavourite()
                        },
                        enabled = isSaved, // web-карточку сначала нужно сохранить
                        colors = IconButtonDefaults.iconButtonColors().copy(
                            containerColor = if (isFavourite) LocalCustomColors.current.closeButton
                            else MaterialTheme.colorScheme.surfaceVariant.copy(0.38f),
                            contentColor = if (isFavourite) LocalCustomColors.current.onCloseButton
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                            imageVector = StarIco,
                            contentDescription = stringResource(
                                if (isSaved) R.string.addToFavourite else R.string.favouriteOnlySaved
                            ),
                        )
                    }
                }
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .pullToRefresh(
                    isRefreshing = isRefreshing,
                    state = pullState,
                    enabled = mangaDexId != null,
                    onRefresh = {
                        tick()
                        isInfoRefreshing = true
                        isContentRefreshing = true
                        updater = !updater
                    }
                ),
            contentPadding = PaddingValues(
                start = horizontal + leftInset,
                end = horizontal + rightInset,
                top = topInset + horizontal + MaterialTheme.spacing.extraLarge,
                bottom = bottomInset + horizontal
            ),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            // 1. баннер + информация
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (isBannerSingle) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(spacing),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        banner()
                        info(Modifier.fillMaxWidth(), Modifier)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                        banner()
                        info(
                            Modifier
                                .weight(1f, fill = false)
                                .widthIn(minInputWidth, maxInputWidth)
                                .heightIn(max = bannerHeight),
                            Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            // 2. описание
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = shown.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 3. вкладки + поиск
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .visible(!isSearching),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth()) {
                                listOf(
                                    MangaPageUiState.Chapters to R.string.chapters,
                                    MangaPageUiState.Linked to R.string.seasons
                                ).forEach { (state, label) ->
                                    Text(
                                        text = stringResource(label),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (uiState == state) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onBackground,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable {
                                                tick()
                                                query = ""
                                                uiState = state
                                            }
                                            .padding(vertical = 12.dp)
                                    )
                                }
                            }

                            val bias by animateFloatAsState(
                                targetValue = if (uiState == MangaPageUiState.Chapters) -1f else 1f
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.5f)
                                        .fillMaxHeight()
                                        .align(BiasAlignment(bias, 0f))
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }

                        IconButton(onClick = {
                            tick()
                            isSearching = true
                        }) {
                            Icon(
                                imageVector = SearchIco,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                            )
                        }
                    }

                    if (isSearching) {
                        Row(
                            modifier = Modifier
                                .matchParentSize()
                                .blockGestures(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = query,
                                onValueChange = {
                                    query = if (uiState == MangaPageUiState.Chapters)
                                        it.filter { c -> c.isDigit() || c == '.' } else it
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .focusRequester(searchFocus),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (uiState == MangaPageUiState.Chapters) KeyboardType.Decimal
                                    else KeyboardType.Text,
                                    imeAction = ImeAction.Search
                                ),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                decorationBox = { inner ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (query.isEmpty()) {
                                            Text(
                                                text = stringResource(
                                                    if (uiState == MangaPageUiState.Chapters) R.string.searchByChapterNumber
                                                    else R.string.searchByName
                                                ),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                            IconButton(onClick = {
                                focusManager.clearFocus()
                                tick()
                                query = ""
                                isSearching = false
                            }) {
                                Icon(
                                    imageVector = CloseIco,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                                )
                            }
                        }
                    }
                }
            }

            if (uiState == MangaPageUiState.Chapters) {
                when (chapters) {
                    MangaLoad.Loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = MaterialTheme.spacing.extraLarge),
                            contentAlignment = Alignment.Center
                        ) { ShapesLoadingIndicator() }
                    }

                    else -> if (shownChapters.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { NothingHere() }
                    } else {
                        items(shownChapters, key = { it.position }) { chapter ->
                            Box(
                                Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        tick()
                                        openChapter(chapter.position)
                                    }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ChapterPreview(chapter, modifier = Modifier.weight(1f))
                                    DownloadMenu(
                                        isAvailable = chapter.downloadableVariants().isNotEmpty(),
                                        onDownload = { onDownloadChapter(card, chapter) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (visibleGroups.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (webRelated is MangaLoad.Loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) { ShapesLoadingIndicator() }
                    } else NothingHere()
                }
            } else {
                items(visibleGroups) { manga ->
                    Box(
                        Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                tick()
                                onOpenCard(manga)
                            }
                    ) { CardPreview(card = manga, isSupportDragging = false) }
                }
            }
        }

        ShapesPullToRefreshIndicator(
            state = pullState,
            isRefreshing = isRefreshing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset)
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    top = topInset + MaterialTheme.spacing.screenHorizontal,
                    start = MaterialTheme.spacing.screenHorizontal + leftInset
                )
        ) {
            CloseButton(
                onClick = {
                    focusManager.clearFocus()
                    tick()
                    closePage()
                }
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = topInset + MaterialTheme.spacing.screenHorizontal,
                    end = MaterialTheme.spacing.screenHorizontal + rightInset
                )
        ) {
            var isExtraMenuOpened by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = {
                    focusManager.clearFocus()
                    tick()
                    isExtraMenuOpened = true
                }) {
                    Icon(
                        imageVector = MoreVertIco,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                    )
                }

                DropDownMenuWithBlur(
                    expanded = { isExtraMenuOpened },
                    onDismissRequest = { isExtraMenuOpened = false },
                    hazeState = LocalHazeLayers.current.mainScreen
                ) {
                    pageActions.forEach { action ->
                        PopupMenuItem(
                            text = stringResource(action.titleId),
                            onClick = {
                                tick()
                                isExtraMenuOpened = false
                                action.onClick()
                            },
                            icon = {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                )
                            }
                        )
                    }

                    PopupMenuItem(
                        text = stringResource(R.string.AboutPage),
                        textColor = MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            tick()
                            isExtraMenuOpened = false
                            isAboutOpened = true
                        },
                        icon = {}
                    )
                }
            }
        }

        if (isAboutOpened) {
            HelpDialog(
                title = stringResource(R.string.AboutPage),
                message = stringResource(R.string.mangaPageAbout),
                onDismiss = { isAboutOpened = false }
            )
        }
    }
}

@Composable
private fun NothingHere() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.nothingIsHere),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ───────────────────────────── элемент главы ─────────────────────────────

/** "Том 2 · Глава 10.5" */
@Composable
fun chapterTitle(chapter: ChapterInfo): String {
    val number = chapter.number?.takeIf { it.isNotBlank() } ?: chapter.position.toString()
    val base = stringResource(R.string.Chapter) + " " + number
    val volume = chapter.volume?.takeIf { it.isNotBlank() } ?: return base
    return stringResource(R.string.volumeShort, volume) + " · " + base
}

/** Языки главы: локальные страницы + переводы MangaDex. */
fun ChapterInfo.languages(): List<String> =
    (pages.flatMap { p -> p.variants.map { it.language } } + variants.map { it.language })
        .map { it.uppercase() }
        .distinct()

@Composable
fun ChapterPreview(chapter: ChapterInfo, modifier: Modifier = Modifier) {
    val alpha = if (chapter.read) 0.5f else 1f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = MaterialTheme.spacing.small, horizontal = MaterialTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = chapterTitle(chapter),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (chapter.name.isNotBlank()) {
                    Text(
                        text = chapter.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val languages = chapter.languages()
                if (languages.isNotEmpty()) {
                    Text(
                        text = languages.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 1
                    )
                }
            }
            if (chapter.read) {
                Icon(
                    imageVector = CheckIco,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                )
            }
        }
        if (!chapter.read && chapter.positionPr > 0f) {
            CardWatchedProgressLine(
                modifier = Modifier.fillMaxWidth(),
                progress = { chapter.positionPr }
            )
        }
    }
}

// ───────────────────────────── утилиты ─────────────────────────────

/**
 * С какой главы продолжать (список по возрастанию).
 * second = true → ничего ещё не читали, кнопка «Начать с первой главы».
 */
internal fun List<ChapterInfo>.continueTarget(): Pair<Int, Boolean>? {
    val asc = sortedBy { it.position }
    if (asc.isEmpty()) return null
    val last = asc.indexOfLast { it.read || it.positionPr > 0f }
    if (last < 0) return asc.first().position to true
    val chapter = asc[last]
    val target = if (chapter.read) asc.getOrNull(last + 1) ?: chapter else chapter
    return target.position to false
}
