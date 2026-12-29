package com.example.garden.ui.screens

import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.garden.AniLibriaClient
import com.example.garden.GlobalSearchState
import com.example.garden.Layer
import com.example.garden.Layer.*
import com.example.garden.OverLayLayer
import com.example.garden.R
import com.example.garden.ResultKeys
import com.example.garden.appsettings.AuthManager
import com.example.garden.database.entities.CardSize
import com.example.garden.database.entities.CarouselType
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LayoutType
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.PageType
import com.example.garden.database.entities.PlayListType
import com.example.garden.database.entities.SizeType
import com.example.garden.musicplayer.artistNames
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.repository.downloads.downloadedFile
import com.example.garden.repository.queue.QueueSource
import com.example.garden.ui.components.AniLibriaReLoginAskBottomSheet
import com.example.garden.ui.components.CardChoice
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.CarouselChildsEdit
import com.example.garden.ui.components.DownloadDialogs
import com.example.garden.ui.components.MainPageBottomBar
import com.example.garden.ui.components.MainPageTopBar
import com.example.garden.ui.components.PageChildsEdit
import com.example.garden.ui.components.YouTubePickerBottomSheet
import com.example.garden.ui.components.icons.AddIco
import com.example.garden.ui.components.icons.DownloadIco2
import com.example.garden.ui.components.icons.EditIco
import com.example.garden.ui.components.icons.ExportIco
import com.example.garden.ui.components.icons.EyeOffIco
import com.example.garden.ui.components.icons.FolderIco
import com.example.garden.ui.components.icons.LinkIco
import com.example.garden.ui.components.icons.LinkOffIco
import com.example.garden.ui.components.icons.PlaylistPlayIco
import com.example.garden.ui.components.icons.SaveIco
import com.example.garden.ui.screens.musicplayer.MorphProgress
import com.example.garden.ui.screens.musicplayer.MusicPlayer
import com.example.garden.ui.theme.LocalWindowInfo
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.ArtistAvatars
import com.example.garden.ui.utils.LocalArtistAvatars
import com.example.garden.ui.utils.RequestNotificationPermissionOnce
import com.example.garden.ui.utils.availableCardTypes
import com.example.garden.ui.utils.hazeSourcesForUpperLayers
import com.example.garden.ui.utils.toLayerCreateCardPage
import com.example.garden.ui.utils.toLayerCreateCarouselPage
import com.example.garden.ui.utils.toObjectData
import com.example.garden.utils.UserMessages
import com.example.garden.utils.audioLink
import com.example.garden.utils.canBeDownloaded
import com.example.garden.utils.getElementType
import com.example.garden.utils.isAutoLinked
import com.example.garden.utils.isLocalId
import com.example.garden.utils.isUnavailable
import com.example.garden.utils.isWebId
import com.example.garden.utils.toLongId
import com.example.garden.utils.withMediaDuration
import com.example.garden.viewmodel.AuthViewModel
import com.example.garden.viewmodel.DownloadsViewModel
import com.example.garden.viewmodel.LayersViewModel
import com.example.garden.viewmodel.MainViewModel
import com.example.garden.viewmodel.MusicPagesViewModel
import com.example.garden.viewmodel.MusicPlayerViewModel
import com.example.garden.viewmodel.MusicSettingsViewModel
import com.example.garden.viewmodel.ObjectLinksViewModel
import com.example.garden.viewmodel.RecentQueriesViewModel
import com.example.garden.viewmodel.ResultSenderViewModel
import com.example.garden.viewmodel.SearchViewModel
import com.example.garden.viewmodel.WatchAllSource
import com.github.wirye.anilibriakt.exception.AniLibriaException
import com.github.wirye.anilibriakt.model.UserProfileFields
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class HazeLayers(
    val mainScreen: HazeState = HazeState(),
)

class HazeStates(
    val hazeStates: List<HazeState> = listOf(HazeState())
)

val LocalHazeLayers = compositionLocalOf { HazeLayers() }
val LocalHazeStates = compositionLocalOf { HazeStates() }


@Composable
fun MainScreen(
    layersViewModel: LayersViewModel,
    resultSenderViewModel: ResultSenderViewModel,
    authViewModel: AuthViewModel,
    recentQueriesViewModel: RecentQueriesViewModel,
    searchViewModel: SearchViewModel,
    objectLinksViewModel: ObjectLinksViewModel,
    musicPagesViewModel: MusicPagesViewModel,
    musicSettingsViewModel: MusicSettingsViewModel,
    downloadsViewModel: DownloadsViewModel,
    authManager: AuthManager,
    messages: UserMessages
) {
    val backStack = layersViewModel.backStack

    val mainViewModel: MainViewModel = viewModel()
    val musicPlayerViewModel: MusicPlayerViewModel = viewModel()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        messages.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    LaunchedEffect(Unit) {
        // вошли в аккаунт AniLibria или вышли из него: избранное другое
        authManager.authStateFlow.map { it.isAniLibriaAuthorized }
            .distinctUntilChanged()
            .drop(1)
            .collect { mainViewModel.onFavouritesChanged() }
    }

    val playingTrack = musicPlayerViewModel.state.collectAsStateWithLifecycle().value.track
    LaunchedEffect(playingTrack != null) {
        if (playingTrack != null) layersViewModel.restoreMusicPlayer(playingTrack)
    }

    val mainPagesBackStack = layersViewModel.mainPagesStack
    val hazeLayers = remember { HazeLayers() }

    val hazeStates = remember(backStack.size) {
        mutableStateOf(List(backStack.size) { HazeState() })
    }

    val artistAvatars = remember { ArtistAvatars(musicPagesViewModel::getArtistAvatar) }

    CompositionLocalProvider(
        LocalHazeStates provides HazeStates(hazeStates.value),
        LocalArtistAvatars provides artistAvatars
    ) {
        CompositionLocalProvider(LocalHazeLayers provides hazeLayers) {
            val coroutine = rememberCoroutineScope()
            var isAnLoginChecked by rememberSaveable { mutableStateOf(false) }
            var isReLoginSheetVisible by remember { mutableStateOf(false) }

            LaunchedEffect(Unit, isAnLoginChecked) {
                coroutine.launch {
                    val token = authManager.getToken()
                    val isAniLibriaAuthorized =
                        authManager.authStateFlow.first().isAniLibriaAuthorized

                    if (token.isNotBlank() || isAniLibriaAuthorized) {
                        AniLibriaClient.account.auth.getProfile(
                            requestedData = listOf(
                                UserProfileFields.NickName
                            )
                        ).onSuccess {
                            isAnLoginChecked = true
                        }.onFailure {
                            if (it is AniLibriaException.InvalidCredentialsException) {
                                isReLoginSheetVisible = true
                            }

                            isAnLoginChecked = true
                        }
                    }
                }
            }

            val bottomBarHeight = remember { mutableStateOf(0.dp) }
            val playerProgress = remember { MorphProgress(0f) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeLayers.mainScreen)
            ) {
                backStack.forEachIndexed { index, layer ->
                    key(layer.id) {
                        if (layer !is Layer.MusicPlayer) {
                            val isTopLayer = index == backStack.lastIndex
                            val canGoBack =
                                ((backStack.firstOrNull { it !is MainPage } != null) || (mainPagesBackStack.size > 1))
                            LayerScreen(
                                layer = layer,
                                isTopLayer = isTopLayer,
                                isOverlay = layer is OverLay,
                                useBlurForDimming = layer is OverLay,
                                closeLayer = {
                                    var close = true

                                    if (layer is OverLay) {
                                        if (layer.info is OverLayLayer.GlobalSearch) {
                                            if (layer.info.state == GlobalSearchState.Found) {
                                                close = false
                                                layer.info.state = GlobalSearchState.Searching
                                                resultSenderViewModel.sendResult(
                                                    ResultKeys.GLOBAL_SEARCH_STATE_CHANGED_TO_SEARCHING,
                                                    ResultKeys.NO_DATA
                                                )
                                            }
                                        }
                                    }

                                    if (close) {
                                        if (layer is VideoPlayer) {
                                            resultSenderViewModel.sendResult(layer.resultKey, "")
                                        }
                                        if (!isTopLayer) {
                                            layersViewModel.removeLayerById(layer.id)
                                        } else {
                                            layersViewModel.popLayer()
                                        }
                                    }
                                },
                                canGoBack = canGoBack,
                                isRootLayer = layer is MainPage,
                                modifier = Modifier
                                    .hazeSourcesForUpperLayers(
                                        LocalHazeStates.current.hazeStates,
                                        index
                                    ),
                                bottomBarHeight = bottomBarHeight.value,
                                layerIndex = index,
                                layersViewModel = layersViewModel,
                                resultSenderViewModel = resultSenderViewModel,
                                authViewModel = authViewModel,
                                recentQueriesViewModel = recentQueriesViewModel,
                                searchViewModel = searchViewModel,
                                objectLinksViewModel = objectLinksViewModel,
                                musicPagesViewModel = musicPagesViewModel,
                                musicSettingsViewModel = musicSettingsViewModel,
                                downloadsViewModel = downloadsViewModel
                            )
                        }
                    }
                }

                val bs = backStack.last()
                val isMainPageOpened = backStack.last { it !is MusicPlayer } is MainPage
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        // уезжает и возвращается вместе с плеером, в том числе за пальцем
                        .graphicsLayer { translationY = size.height * playerProgress.value }
                ) {
                    AnimatedVisibility(
                        visible = isMainPageOpened,
                        enter = fadeIn(tween(300)) + slideInVertically(
                            animationSpec = tween(300),
                            initialOffsetY = { it / 2 }
                        ),
                        // страницу открыли из развёрнутого плеера: панель и так за экраном, и показывать её незачем
                        exit = if (Snapshot.withoutReadObservation { playerProgress.value } > 0.5f) ExitTransition.None
                        else fadeOut(tween(300)) + slideOutVertically(
                            animationSpec = tween(300),
                            targetOffsetY = { it / 2 }
                        )
                    ) {
                        MainPageBottomBar(
                            active = backStack.last() is MainPage,
                            heightState = { bottomBarHeight.value = it },
                            {
                                val bsLast = backStack.last()
                                if (bsLast is MainPage) {
                                    if (bsLast.page != PageType.Home) {
                                        layersViewModel.openLayer(
                                            MainPage(PageType.Home, mutableMapOf(), 0)
                                        )
                                    }
                                }
                            },
                            {
                                val bsLast = backStack.last()
                                if (bsLast is MainPage) {
                                    if (bsLast.page != PageType.Anime) {
                                        layersViewModel.openLayer(
                                            MainPage(PageType.Anime, mutableMapOf(), 0)
                                        )
                                    }
                                }
                            },
                            {
                                val bsLast = backStack.last()
                                if (bsLast is MainPage) {
                                    if (bsLast.page != PageType.Music) {
                                        layersViewModel.openLayer(
                                            MainPage(PageType.Music, mutableMapOf(), 0)
                                        )
                                    }
                                }
                            },
                            {
                                val bsLast = backStack.last()
                                if (bsLast is MainPage) {
                                    if (bsLast.page != PageType.Manga) {
                                        layersViewModel.openLayer(
                                            MainPage(PageType.Manga, mutableMapOf(), 0)
                                        )
                                    }
                                }
                            },
                            pageState = if (bs is MainPage) bs.page else PageType.Home
                        )
                    }
                }

                MusicPlayer(
                    layersViewModel = layersViewModel,
                    bottomBarVisible = isMainPageOpened,
                    bottomBarHeight = bottomBarHeight.value,
                    musicPlayerViewModel = musicPlayerViewModel,
                    onOpenArtist = { rawArtist ->
                        coroutine.launch {
                            val artist = mainViewModel.getArtistCard(parseArtistRef(rawArtist))
                            mainViewModel.registerOpen(artist)
                            // открытие слоя само сворачивает плеер
                            layersViewModel.openLayer(ArtistPage(card = artist))
                        }
                    },
                    progress = playerProgress,
                    getTrackActions = { track ->
                        listOfNotNull(
                            editAction(track) {
                                coroutine.launch {
                                    mainViewModel.getEditPage(track.id.toLongId())?.let(layersViewModel::openLayer)
                                }
                            },
                            downloadAction(track) {
                                coroutine.launch {
                                    // строка очереди помнит трек таким, каким он был при запуске
                                    val saved = track.id.takeIf { it.isLocalId() }
                                        ?.let { mainViewModel.getRootObjectById(it.toLongId()) as? ObjectData.Card.Music }
                                    downloadsViewModel.download(saved ?: track)
                                }
                            },
                            exportAction(track) { downloadsViewModel.export(track) },
                            changeLinkAction(track) { musicPlayerViewModel.changeCurrentLink(track) }
                        )
                    },
                    onToggleFavourite = { track ->
                        coroutine.launch {
                            mainViewModel.updateFavourite(track.id.toLongId(), !track.favourite)
                        }
                    }
                )

                val downloads by downloadsViewModel.downloads.collectAsStateWithLifecycle()
                if (downloads.isNotEmpty()) RequestNotificationPermissionOnce()

                DownloadDialogs(downloadsViewModel)

                val linkRequest by musicPlayerViewModel.linkRequest.collectAsStateWithLifecycle()
                linkRequest?.let { request ->
                    YouTubePickerBottomSheet(
                        query = (request.card.artistNames() + request.card.name).joinToString(" "),
                        onPick = musicPlayerViewModel::onLinkPicked,
                        onDismiss = musicPlayerViewModel::dismissLinkRequest
                    )
                }

                Box {
                    if (isReLoginSheetVisible) {
                        AniLibriaReLoginAskBottomSheet(
                            onDismiss = { isReLoginSheetVisible = false },
                            onSuccess = {
                                isReLoginSheetVisible = false

                                layersViewModel.openLayer(
                                    AniLibertyLoginPage()
                                )

                                coroutine.launch {
                                    AniLibriaClient.account.auth.logout()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** null: карточка не локальная, и редактировать нечего */
private fun editAction(card: ObjectData.Card, onClick: () -> Unit): CardExtraAction? =
    if (!card.id.isLocalId() || card.id.toLongId() <= 0L) null
    else CardExtraAction(titleId = R.string.edit, icon = EditIco, onClick = onClick)

/** null: скачивать нечего, либо всё уже на устройстве */
private fun downloadAction(card: ObjectData.Card, onClick: () -> Unit): CardExtraAction? =
    if (!card.canBeDownloaded) null
    else CardExtraAction(titleId = R.string.download, icon = DownloadIco2, onClick = onClick)

/** null: в данных приложения файла этого трека нет */
private fun exportAction(card: ObjectData.Card, onClick: () -> Unit): CardExtraAction? =
    if ((card as? ObjectData.Card.Music)?.downloadedFile == null) null
    else CardExtraAction(titleId = R.string.exportTrack, icon = ExportIco, onClick = onClick)

/** null: трек играет из файла, и ссылка ему не нужна */
private fun changeLinkAction(card: ObjectData.Card, onClick: () -> Unit): CardExtraAction? =
    if (card !is ObjectData.Card.Music || card.audioLink() is LinkData.Device) null
    else CardExtraAction(titleId = R.string.changeLink, icon = LinkIco, onClick = onClick)

val LocalLayerIndex = compositionLocalOf { 0 }

@Composable
private fun LayerContent(
    modifier: Modifier = Modifier,
    layersViewModel: LayersViewModel,
    layer: Layer,
    closeLayer: () -> Unit,
    isTopLayer: Boolean,
    bottomBarHeight: Dp,
    layerIndex: Int,
    resultSenderViewModel: ResultSenderViewModel,
    authViewModel: AuthViewModel,
    recentQueriesViewModel: RecentQueriesViewModel,
    searchViewModel: SearchViewModel,
    objectLinksViewModel: ObjectLinksViewModel,
    musicPagesViewModel: MusicPagesViewModel,
    musicSettingsViewModel: MusicSettingsViewModel,
    downloadsViewModel: DownloadsViewModel
) {
    val mainViewModel: MainViewModel = viewModel()
    val musicPlayerViewModel: MusicPlayerViewModel = viewModel()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    fun playFirst(
        candidates: List<ObjectData.Card.Music>,
        source: (ObjectData.Card.Music) -> QueueSource
    ) = musicPlayerViewModel.playFirst(candidates, source) { card ->
        layersViewModel.openLayer(MusicPlayer(card = card))
    }

    fun playTrack(card: ObjectData.Card.Music, source: QueueSource) =
        musicPlayerViewModel.playTrack(card, source) { layersViewModel.openLayer(MusicPlayer(card = it)) }

    /** Играть именно трек [startIndex], а если его нет, с первого, который можно проиграть. */
    fun playTracks(tracks: List<ObjectData.Card.Music>, startIndex: Int?, source: QueueSource) {
        if (startIndex != null) playTrack(tracks[startIndex], source)
        else playFirst(tracks.filter { !it.isUnavailable }) { source }
    }

    suspend fun <T : ObjectData.Card> findLocalVersion(card: T): ObjectData.Card? = when {
        card.id.isLocalId() -> mainViewModel.getRootObjectById(card.id.toLongId()) as? ObjectData.Card
        card is ObjectData.Card.Anime -> card.anilibriaCardId?.let { mainViewModel.getCardByAniLibriaCardId(it) }
        card is ObjectData.Card.Manga -> card.mangadexCardId?.let { mainViewModel.getCardByMangaDexCardId(it) }
        else -> null
    } ?: card.externalId?.let { mainViewModel.getCardByExternalId(it, card.getElementType()) }

    fun openCard(data: ObjectData) {
        if (data !is ObjectData.Card) return
        coroutineScope.launch {
            val card = findLocalVersion(data) ?: if (data.id.isLocalId()) return@launch else data

            when (card) {
                is ObjectData.Card.Anime -> layersViewModel.openLayer(
                    AnimePage(
                        card = card,
                        uiState = AnimePageUiState.Episodes
                    )
                )

                is ObjectData.Card.Manga -> layersViewModel.openLayer(
                    MangaPage(
                        card = card,
                        uiState = MangaPageUiState.Chapters
                    )
                )

                is ObjectData.Card.Artist -> layersViewModel.openLayer(ArtistPage(card = card))
                is ObjectData.Card.Album -> layersViewModel.openLayer(AlbumPage(card = card))
                is ObjectData.Card.Playlist -> layersViewModel.openLayer(PlaylistPage(card = card))

                is ObjectData.Card.Music -> {
                    playTrack(card, QueueSource.Single)
                    // прослушивание засчитывает сервис, а не нажатие
                    return@launch
                }
            }
            mainViewModel.registerOpen(card)
        }
    }

    fun getCardActions(
        card: ObjectData.Card,
        collectionType: CollectionType = CollectionType.None
    ): List<CardExtraAction> = buildList {
        if (card is ObjectData.Card.Music && !card.isUnavailable) {
            add(
                CardExtraAction(
                    titleId = R.string.playNext,
                    icon = PlaylistPlayIco,
                    onClick = { musicPlayerViewModel.playNext(card) }
                )
            )
        }
        if (card.id.isWebId()) {
            add(
                CardExtraAction(
                    titleId = R.string.save,
                    icon = SaveIco,
                    onClick = { downloadsViewModel.save(card) }
                )
            )
        }
        downloadAction(card) {
            coroutineScope.launch {
                // в карусели может лежать ссылка на карточку, а меняется всегда оригинал
                downloadsViewModel.download(findLocalVersion(card) ?: card)
            }
        }?.let(::add)
        exportAction(card) { downloadsViewModel.export(card as ObjectData.Card.Music) }?.let(::add)
        changeLinkAction(card) {
            coroutineScope.launch {
                val current = (findLocalVersion(card) ?: card) as? ObjectData.Card.Music ?: return@launch
                musicPlayerViewModel.changeLink(current) { layersViewModel.openLayer(MusicPlayer(card = it)) }
            }
        }?.let(::add)
        if (card.isAutoLinked) {
            add(
                CardExtraAction(
                    titleId = R.string.wrongMatch,
                    icon = LinkOffIco,
                    onClick = { mainViewModel.rejectMatch(card) }
                )
            )
        }
        if (collectionType == CollectionType.Latest || collectionType == CollectionType.SpeedDial) {
            add(
                CardExtraAction(
                    titleId = R.string.removeFromList,
                    icon = EyeOffIco,
                    onClick = { mainViewModel.removeFromCollection(collectionType, card) }
                )
            )
        }
    }

    /** На странице карточки её можно ещё и отредактировать: в каруселях этот пункт есть у самой карточки. */
    fun getPageActions(card: ObjectData.Card): List<CardExtraAction> {
        val edit = editAction(card) {
            coroutineScope.launch {
                mainViewModel.getEditPage(card.id.toLongId())?.let(layersViewModel::openLayer)
            }
        }
        return listOfNotNull(edit) + getCardActions(card)
    }

    fun openEditCardPage(data: ObjectData.Card, parentId: Long, carouselType: CarouselType) {
        coroutineScope.launch {
            val info = mainViewModel.getRootObjectById(data.id.toLongId()) as? ObjectData.Card ?: return@launch
            layersViewModel.openLayer(
                info.toLayerCreateCardPage(
                    parentId = parentId,
                    carouselType = carouselType
                )
            )
        }
    }

    CompositionLocalProvider(LocalLayerIndex provides layerIndex) {
        Box(modifier = modifier.fillMaxSize()) {
            val haptic = LocalHapticFeedback.current

            var deleteAuthorState by rememberSaveable { mutableStateOf(Triple(false, "", -1L)) }
            if (deleteAuthorState.first && deleteAuthorState.third != -1L) {
                AlertDialog(
                    onDismissRequest = { deleteAuthorState = Triple(false, "", -1L) },
                    title = {
                        Text(text = stringResource(R.string.DeleteAuthor) + " ${deleteAuthorState.second}?")
                    },
                    text = {
                        Text(text = stringResource(R.string.DeleteAuthorWarning))
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                coroutineScope.launch {
                                    mainViewModel.deleteObjectById(deleteAuthorState.third)
                                    deleteAuthorState = Triple(false, "", -1L)
                                }
                            }
                        ) {
                            Text(text = stringResource(R.string.delete))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                deleteAuthorState = Triple(false, "", -1L)
                            }
                        ) {
                            Text(text = stringResource(R.string.Cancel))
                        }
                    }
                )
            }

            fun deleteCard(id: String) {
                coroutineScope.launch {
                    val card = mainViewModel.getRootObjectById(id.toLongId())
                    if (card is ObjectData.Card.Artist) {
                        deleteAuthorState = Triple(true, card.name, id.toLongId())
                    } else {
                        mainViewModel.deleteObjectById(id.toLongId())
                    }
                }
            }

            when (layer) {
                is MainPage -> {
                    val topBarHeightState = remember { mutableStateOf(0.dp) }

                    var editingCarouselId by remember { mutableLongStateOf(-1L) }

                    var isEditCarouselChildsExpanded by rememberSaveable { mutableStateOf(false) }
                    if (isEditCarouselChildsExpanded && editingCarouselId != -1L) {
                        CarouselChildsEdit(
                            id = editingCarouselId,
                            mainViewModel = mainViewModel,
                            onDismiss = { isEditCarouselChildsExpanded = false },
                            onSave = {
                                coroutineScope.launch {
                                    mainViewModel.updateCardsPositions(it)
                                }
                            }
                        )
                    }

                    var isEditPageChildsExpanded by rememberSaveable { mutableStateOf(false) }
                    if (isEditPageChildsExpanded) {
                        PageChildsEdit(
                            page = layer.page,
                            mainViewModel = mainViewModel,
                            onDismiss = { isEditPageChildsExpanded = false },
                            onSave = {
                                coroutineScope.launch {
                                    mainViewModel.updateCarouselsPosition(it)
                                }
                            }
                        )
                    }

                    MainPageTopBar(
                        offsetPx = { 0f },
                        active = false,
                        heightState = { topBarHeightState.value = it },
                        onSearch = {},
                        onSettings = {},
                        onAddCarousel = {},
                        onEdit = {},
                        onSavedPage = {}
                    )

                    var isCardChoiceExpandedState by rememberSaveable {
                        mutableStateOf(
                            Triple(
                                -1L,
                                false,
                                CarouselType.Anime
                            )
                        )
                    }
                    if (isCardChoiceExpandedState.second && isCardChoiceExpandedState.first != -1L) {
                        CardChoice(
                            searchViewModel = searchViewModel,
                            isSingleChoice = true,
                            cardTypes = isCardChoiceExpandedState.third.availableCardTypes(),
                            initCardsList = emptyList(),
                            onDismiss = {
                                isCardChoiceExpandedState = Triple(-1L, false, CarouselType.Anime)
                            },
                            onApply = {
                                coroutineScope.launch {
                                    mainViewModel.insertObjectWithLinkInsert(
                                        parentId = isCardChoiceExpandedState.first,
                                        targetId = it.first()
                                    )
                                }
                            }
                        )
                    }

                    var isCreateCardChoiceExpandedState by rememberSaveable {
                        mutableStateOf(
                            Triple(
                                -1L,
                                false,
                                CarouselType.Anime
                            )
                        )
                    }
                    Box {
                        CreateCardChoice(
                            expanded = isCreateCardChoiceExpandedState.second,
                            hazeState = LocalHazeLayers.current.mainScreen,
                            onDismiss = {
                                isCreateCardChoiceExpandedState = Triple(
                                    isCreateCardChoiceExpandedState.first,
                                    false,
                                    isCreateCardChoiceExpandedState.third
                                )
                            },
                            onAddCard = {
                                if (isCreateCardChoiceExpandedState.first != -1L) {
                                    layersViewModel.openLayer(
                                        CreateCardPage(
                                            parentId = isCreateCardChoiceExpandedState.first,
                                            name = "",
                                            description = "",
                                            authorsList = listOf(),
                                            genreList = emptyList(),
                                            episodesList = emptyList(),
                                            cardType = isCreateCardChoiceExpandedState.third.availableCardTypes()
                                                .firstOrNull() ?: ElementType.AnimeCard,
                                            chaptersList = emptyList(),
                                            cardsList = emptyList(),
                                            carouselType = isCreateCardChoiceExpandedState.third,
                                            playlistType = PlayListType.Music,
                                        )
                                    )
                                }
                                isCreateCardChoiceExpandedState = Triple(
                                    isCreateCardChoiceExpandedState.first,
                                    false,
                                    isCreateCardChoiceExpandedState.third
                                )
                            },
                            onPickCard = {
                                isCardChoiceExpandedState = Triple(
                                    isCreateCardChoiceExpandedState.first,
                                    true,
                                    isCreateCardChoiceExpandedState.third
                                )
                                isCreateCardChoiceExpandedState =
                                    Triple(-1L, false, isCreateCardChoiceExpandedState.third)
                            }
                        )
                    }

                    val downloads by downloadsViewModel.downloads.collectAsStateWithLifecycle()
                    MainPage(
                        isSupportCreating = true,
                        onDownloads = if (downloads.isEmpty()) null else {
                            { layersViewModel.openLayer(Downloads()) }
                        },
                        viewModel = mainViewModel,
                        layer = layer,
                        isTopLayer = isTopLayer,
                        topBarHeight = topBarHeightState.value,
                        bottomBarHeight = bottomBarHeight,
                        openSettings = {
                            layersViewModel.openLayer(AppSettings())
                        },
                        openCreateCardPage = { parentId, carouselType ->
                            isCreateCardChoiceExpandedState =
                                Triple(parentId.toLongId(), true, carouselType)
                        },
                        openCreateCarouselPage = {
                            layersViewModel.openLayer(
                                CreateCarouselPage(
                                    name = "",
                                    carouselType = CarouselType.Anime,
                                    layoutType = LayoutType.DEFAULT,
                                    page = layer.page,
                                    childsSize = CardSize.MEDIUM,
                                    carouselCollectionType = CollectionType.None,
                                    childsShowName = true,
                                    childsShowAuthor = true,
                                    childsCornerRadius = SizeType.MEDIUM,
                                    childsNamePosition = 0,
                                    dovodchik = false,
                                    showDovodchikDots = false,
                                    objectsInOneLine = null,
                                    maxLines = null
                                )
                            )
                        },
                        openEditCarouselPage = {
                            coroutineScope.launch {
                                val info =
                                    mainViewModel.getRootObjectById(it.id.toLongId()) as? ObjectData.Carousel
                                        ?: return@launch
                                layersViewModel.openLayer(
                                    info.toLayerCreateCarouselPage(page = layer.page)
                                )
                            }
                        },
                        openEditCardPage = { data, parentId, carouselType ->
                            openEditCardPage(data, parentId.toLongId(), carouselType)
                        },
                        openEditPage = {
                            isEditPageChildsExpanded = true
                        },
                        openCarouselChildsEdit = {
                            editingCarouselId = it.toLongId()
                            isEditCarouselChildsExpanded = true
                        },
                        deleteCard = ::deleteCard,
                        deleteCarousel = { id ->
                            coroutineScope.launch {
                                mainViewModel.deleteObjectById(id.toLongId())
                            }
                        },
                        openGlobalSearch = {
                            layersViewModel.openLayer(
                                layer = OverLay(
                                    info = OverLayLayer.GlobalSearch(
                                        state = GlobalSearchState.Searching
                                    )
                                )
                            )
                        },
                        openSavedPage = {
                            layersViewModel.openLayer(layer = UnspecifiedPage())
                        },
                        onClickCard = {
                            openCard(it)
                        },
                        onWatchAll = { carousel ->
                            layersViewModel.openLayer(
                                WatchAll(
                                    title = carousel.name,
                                    source = WatchAllSource.Carousel(
                                        id = carousel.id.toLongId(),
                                        carouselType = carousel.carouselType,
                                        collectionType = carousel.carouselCollectionType
                                    )
                                )
                            )
                        },
                        getCardActions = ::getCardActions
                    )
                }

                is AnimePage -> {
                    AnimePage(
                        layer = layer,
                        mainViewModel = mainViewModel,
                        resultSenderViewModel = resultSenderViewModel,
                        objectLinksViewModel = objectLinksViewModel,
                        closePage = closeLayer,
                        onDownloadEpisode = downloadsViewModel::download,
                        onOpenEpisode = { card, episodes, epNum, key ->
                            layersViewModel.openLayer(
                                layer = VideoPlayer(
                                    resultKey = key,
                                    episodesList = episodes,
                                    titleName = card.name,
                                    cardId = card.id.toLongId(),
                                    anilibriaCardId = card.anilibriaCardId,
                                    startEpisodePosition = epNum,
                                    lastVoiceName = card.lastVoiceName
                                )
                            )
                        },
                        onOpenCard = {
                            openCard(it)
                        },
                        getPageActions = { getPageActions(it) }
                    )
                }

                is VideoPlayer -> {
                    LaunchedEffect(Unit) {
                        musicPlayerViewModel.pause()
                    }

                    EpisodePlayerScreen(
                        episodes = layer.episodesList,
                        title = layer.titleName,
                        id = layer.cardId,
                        aniLibriaCardId = layer.anilibriaCardId,
                        closeLayer = closeLayer,
                        mainViewModel = mainViewModel,
                        startEpisodePosition = layer.startEpisodePosition,
                        lastVoiceName = layer.lastVoiceName
                    )
                }

                is OverLay -> {
                    when (layer.info) {
                        is OverLayLayer.GlobalSearch -> {
                            GlobalSearch(
                                closeLayer = closeLayer,
                                recentQueriesViewModel = recentQueriesViewModel,
                                searchViewModel = searchViewModel,
                                resultSenderViewModel = resultSenderViewModel,
                                layer = layer,
                                onCardClick = { openCard(it) },
                                getCardActions = { getCardActions(it) }
                            )
                        }
                    }
                }

                is CreateCardPage -> {
                    val coroutineScope = rememberCoroutineScope()

                    CreateCardPage(
                        objectLinksViewModel = objectLinksViewModel,
                        searchViewModel = searchViewModel,
                        layer = layer,
                        layersViewModel = layersViewModel,
                        resultSenderViewModel = resultSenderViewModel,
                        onClose = closeLayer,
                        onCloseAndApply = { objData, layer ->
                            coroutineScope.launch {
                                mainViewModel.saveObject(objData.withMediaDuration(context), PageType.Home, layer.parentId)
                                val linkTargetObjId = layer.linkTargetObjId
                                try {
                                    if (objData.id.isLocalId() && (objData.id.toLongId() != 0L || objData.id.toLongId() != -1L)) {
                                        objectLinksViewModel.addSmartLink(objData.id.toLongId(), linkTargetObjId)
                                    }
                                } catch (e: Exception) {
                                    Log.e("e", "$e")
                                }
                            }
                            closeLayer()
                        }
                    )
                }

                is PageWithSearch -> {
                    PageWithSearch(
                        layer = layer,
                        resultSenderViewModel = resultSenderViewModel,
                        layersViewModel = layersViewModel,
                        onClose = { closeLayer() }
                    )
                }

                is CreateCarouselPage -> {
                    val mainViewModel: MainViewModel = viewModel()
                    val coroutineScope = rememberCoroutineScope()

                    CreateCarouselPage(
                        layer = layer,
                        onClose = { closeLayer() },
                        onSaveAndClose = { info ->
                            coroutineScope.launch {
                                val data = info.toObjectData()
                                mainViewModel.saveObject(data, page = layer.page, parentId = null)
                            }
                            closeLayer()
                        }
                    )
                }

                is AppSettings -> {
                    AppSettings(
                        authViewModel = authViewModel,
                        musicSettingsViewModel = musicSettingsViewModel,
                        layersViewModel = layersViewModel,
                        onClose = closeLayer
                    )
                }

                is AniLibertyLoginPage -> {
                    AniLibertyLoginPage(
                        modifier = Modifier.fillMaxSize(),
                        authViewModel = authViewModel,
                        onClose = closeLayer
                    )
                }

                is UnspecifiedPage -> {
                    val coroutineScope = rememberCoroutineScope()
                    UnspecifiedPageScreen(
                        mainViewModel = mainViewModel,
                        layer = layer,
                        closeLayer = closeLayer,
                        onClickCard = { openCard(it) },
                        getCardActions = { getCardActions(it) },
                        deleteCard = ::deleteCard,
                        openEditCardPage = { data ->
                            openEditCardPage(data, parentId = 1L, carouselType = CarouselType.Anime)
                        },
                        openCreateCardPage = {
                            layersViewModel.openLayer(
                                CreateCardPage(
                                    parentId = 1L,
                                    name = "",
                                    description = "",
                                    authorsList = listOf(),
                                    genreList = emptyList(),
                                    episodesList = emptyList(),
                                    cardType = ElementType.AnimeCard,
                                    chaptersList = emptyList(),
                                    cardsList = emptyList(),
                                    carouselType = CarouselType.All,
                                    playlistType = PlayListType.Music,
                                )
                            )
                        }
                    )
                }

                is Downloads -> DownloadsScreen(
                    viewModel = downloadsViewModel,
                    onClose = closeLayer
                )

                is YouTubeLoginPage -> YouTubeLoginPage(
                    onSave = { cookies -> musicSettingsViewModel.saveYouTubeLogin(cookies, onSaved = closeLayer) },
                    onClose = closeLayer
                )

                is AboutAppPage -> {
                    AboutAppScreen(
                        onClose = closeLayer
                    )
                }

                is MangaPage -> MangaPage(
                    layer = layer,
                    mainViewModel = mainViewModel,
                    resultSenderViewModel = resultSenderViewModel,
                    objectLinksViewModel = objectLinksViewModel,
                    closePage = { closeLayer() },
                    onDownloadChapter = downloadsViewModel::download,
                    onOpenChapter = { card, chapters, start, key ->
                        layersViewModel.openLayer(
                            MangaReader(
                                chapters = chapters,
                                title = card.name,
                                cardId = (card.id.takeIf { it.isLocalId() }?.toLongId()?.takeIf { it > 0 }) ?: -1L,
                                startChapterPosition = start,
                                lastTranslation = card.lastTranslation,
                                resultKey = key,
                                mangaDexCardId = card.mangadexCardId
                            )
                        )
                    },
                    onOpenCard = { openCard(it) },
                    getPageActions = { getPageActions(it) }
                )

                is MangaReader -> MangaReaderScreen(
                    chapters = layer.chapters,
                    title = layer.title,
                    // у веб-карточки в БД ничего нет, поэтому сохранять прогресс некуда
                    id = layer.cardId.takeIf { it > 0 },
                    closeLayer = {
                        resultSenderViewModel.sendResult(layer.resultKey, Unit) // как при закрытии плеера
                        closeLayer()
                    },
                    mainViewModel = mainViewModel,
                    startChapterPosition = layer.startChapterPosition,
                    lastTranslation = layer.lastTranslation,
                )

                is MusicPlayer -> {}

                is ArtistPage -> ArtistPage(
                    layer = layer,
                    mainViewModel = mainViewModel,
                    musicPagesViewModel = musicPagesViewModel,
                    closePage = closeLayer,
                    onOpenCard = { openCard(it) },
                    onPlay = { playTracks(it, startIndex = null, source = QueueSource.Single) },
                    onRadio = { artist ->
                        musicPlayerViewModel.playRadio(artist) { card ->
                            layersViewModel.openLayer(MusicPlayer(card = card))
                        }
                    },
                    onWatchAll = { title, source ->
                        layersViewModel.openLayer(WatchAll(title = title, source = source))
                    },
                    getPageActions = { getPageActions(it) },
                    getCardActions = { getCardActions(it) }
                )

                is AlbumPage -> AlbumPage(
                    layer = layer,
                    mainViewModel = mainViewModel,
                    musicPagesViewModel = musicPagesViewModel,
                    closePage = closeLayer,
                    onOpenArtist = { openCard(it) },
                    onPlay = { tracks, startIndex ->
                        playTracks(tracks, startIndex, QueueSource.Album(tracks))
                    },
                    getPageActions = { getPageActions(it) },
                    getCardActions = { getCardActions(it) }
                )

                is PlaylistPage -> PlaylistPage(
                    layer = layer,
                    mainViewModel = mainViewModel,
                    musicPagesViewModel = musicPagesViewModel,
                    closePage = closeLayer,
                    onOpenCard = { openCard(it) },
                    onPlay = { tracks, startIndex ->
                        playTracks(tracks, startIndex, QueueSource.Playlist(tracks))
                    },
                    getPageActions = { getPageActions(it) },
                    getCardActions = { getCardActions(it) }
                )

                is WatchAll -> WatchAllPage(
                    layer = layer,
                    musicPagesViewModel = musicPagesViewModel,
                    closePage = closeLayer,
                    onRefresh = { source ->
                        if (source is WatchAllSource.Carousel) mainViewModel.updateCollection(source.collectionType)
                    },
                    onOpenCard = { openCard(it) },
                    onEditCard = { card ->
                        val source = layer.source as? WatchAllSource.Carousel ?: return@WatchAllPage
                        openEditCardPage(card, source.id, source.carouselType)
                    },
                    onDeleteCard = ::deleteCard,
                    getCardActions = { card ->
                        getCardActions(
                            card,
                            (layer.source as? WatchAllSource.Carousel)?.collectionType ?: CollectionType.None
                        )
                    }
                )

                is LyricsEditor -> {
                    LyricsEditorPage(
                        layer,
                        closeLayer = closeLayer,
                        closeAndApply = {
                            resultSenderViewModel.sendResult(layer.resultKey, it)
                            closeLayer()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun LayerScreen(
    modifier: Modifier = Modifier,
    layer: Layer,
    bottomBarHeight: Dp,
    layerIndex: Int,
    layersViewModel: LayersViewModel,
    isTopLayer: Boolean,
    isOverlay: Boolean,
    isRootLayer: Boolean,
    canGoBack: Boolean,
    useBlurForDimming: Boolean = false,
    closeLayer: () -> Unit,
    resultSenderViewModel: ResultSenderViewModel,
    authViewModel: AuthViewModel,
    recentQueriesViewModel: RecentQueriesViewModel,
    searchViewModel: SearchViewModel,
    objectLinksViewModel: ObjectLinksViewModel,
    musicPagesViewModel: MusicPagesViewModel,
    musicSettingsViewModel: MusicSettingsViewModel,
    downloadsViewModel: DownloadsViewModel
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenWidthPx = with(density) { LocalWindowInfo.current.widthDp.toPx() }

    val isSwipeFromLeft = remember { Animatable(1f) }

    val shouldAnimateEnter = isTopLayer && !isOverlay && !isRootLayer

    val scale = remember { Animatable(if (shouldAnimateEnter) 0.85f else 1.0f) }
    val translationX = remember { Animatable(if (shouldAnimateEnter) screenWidthPx else 0f) }
    val overlayContentAlpha = remember { Animatable(if (isOverlay) 0f else 1f) }

    val dimAlpha = remember { Animatable(0f) }

    LaunchedEffect(isTopLayer) {
        if (isTopLayer && !isRootLayer) {
            dimAlpha.animateTo(0.5f, tween(250))
        }
    }

    LaunchedEffect(isTopLayer) {
        if (isTopLayer && !isRootLayer) {
            if (isOverlay) {
                overlayContentAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 200, delayMillis = 100)
                )
            } else {
                launch {
                    translationX.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
                }
                launch {
                    scale.animateTo(
                        1.0f,
                        tween(300, delayMillis = 100, easing = FastOutSlowInEasing)
                    )
                }
            }
        }
    }

    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    val close = {
        coroutineScope.launch {
            if (isOverlay && !(layer is OverLay && layer.info is OverLayLayer.GlobalSearch && layer.info.state == GlobalSearchState.Found)) {
                launch {
                    overlayContentAlpha.animateTo(0f, tween(150))
                }
                launch {
                    dimAlpha.animateTo(0f, tween(durationMillis = 75, delayMillis = 75))
                }
                delay(150.milliseconds)
                closeLayer()
            } else if (!isRootLayer && !(layer is OverLay && layer.info is OverLayLayer.GlobalSearch && layer.info.state == GlobalSearchState.Found)) {
                val isQuickSwipe = scale.value > 0.95f

                if (isQuickSwipe) {
                    launch {
                        scale.animateTo(0.9f, tween(100))
                    }
                    launch {
                        translationX.animateTo(
                            targetValue = screenWidthPx,
                            animationSpec = tween(
                                durationMillis = 200,
                                delayMillis = 100,
                                easing = FastOutSlowInEasing
                            )
                        )
                    }
                    launch {
                        dimAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = 200,
                                delayMillis = 100
                            )
                        )
                    }
                    delay(300.milliseconds)
                } else {
                    launch {
                        translationX.animateTo(
                            targetValue = screenWidthPx,
                            animationSpec = tween(
                                durationMillis = 200,
                                easing = FastOutSlowInEasing
                            )
                        )
                    }
                    launch {
                        dimAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 200)
                        )
                    }
                    delay(200.milliseconds)
                }
                closeLayer()
            } else {
                closeLayer()
            }
        }
    }

    DisposableEffect(isTopLayer, canGoBack) {
        if (!isTopLayer || !canGoBack) {
            onDispose {}
        } else {
            val callback = object : OnBackPressedCallback(true) {

                override fun handleOnBackStarted(backEvent: BackEventCompat) {
                    val isLeft = backEvent.touchX <= (screenWidthPx / 2f)

                    coroutineScope.launch {
                        isSwipeFromLeft.snapTo(if (isLeft) 1f else -1f)
                    }
                }

                override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                    val progress = backEvent.progress
                    val direction = isSwipeFromLeft.value

                    coroutineScope.launch {
                        if (isOverlay && !(layer is OverLay && layer.info is OverLayLayer.GlobalSearch && layer.info.state == GlobalSearchState.Found)) {
                            overlayContentAlpha.snapTo(1.0f - progress)
                        } else if (!isRootLayer && !(layer is OverLay && layer.info is OverLayLayer.GlobalSearch && layer.info.state == GlobalSearchState.Found)) {
                            val currentScale = 1.0f - (progress * 0.15f)
                            val currentTranslation = direction * progress * (screenWidthPx * 0.25f)
                            scale.snapTo(currentScale)
                            translationX.snapTo(currentTranslation)
                            dimAlpha.snapTo(0.5f * (1.0f - progress))
                        }
                    }
                }

                override fun handleOnBackPressed() {
                    close()
                }

                override fun handleOnBackCancelled() {
                    coroutineScope.launch { scale.animateTo(1.0f, tween(150)) }
                    coroutineScope.launch { translationX.animateTo(0f, tween(150)) }
                    coroutineScope.launch { overlayContentAlpha.animateTo(1.0f, tween(150)) }
                    coroutineScope.launch { dimAlpha.animateTo(0.5f, tween(150)) }
                }
            }

            backDispatcher?.addCallback(callback)

            onDispose {
                callback.remove()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isTopLayer && !isRootLayer && dimAlpha.value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useBlurForDimming) {
                            Modifier
                                .background(Color.Black.copy(alpha = dimAlpha.value))
                                .hazeEffect(
                                    LocalHazeStates.current.hazeStates[layerIndex],
                                    style = HazeMaterials.thin()
                                )
                        } else {
                            Modifier.background(Color.Black.copy(alpha = dimAlpha.value))
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        closeLayer()
                    }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.translationX = translationX.value
                    alpha = if (isOverlay) overlayContentAlpha.value else 1f
                }
        ) {
            LayerContent(
                layer = layer,
                closeLayer = { close() },
                isTopLayer = isTopLayer,
                bottomBarHeight = bottomBarHeight,
                layerIndex = layerIndex,
                layersViewModel = layersViewModel,
                resultSenderViewModel = resultSenderViewModel,
                authViewModel = authViewModel,
                recentQueriesViewModel = recentQueriesViewModel,
                searchViewModel = searchViewModel,
                objectLinksViewModel = objectLinksViewModel,
                musicPagesViewModel = musicPagesViewModel,
                musicSettingsViewModel = musicSettingsViewModel,
                downloadsViewModel = downloadsViewModel
            )
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun CreateCardChoice(
    expanded: Boolean,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onAddCard: () -> Unit,
    onPickCard: () -> Unit
) {
    val density = LocalDensity.current
    val topInsetPx = WindowInsets.safeDrawing.getTop(density)
    val rightInsetPx = WindowInsets.safeDrawing.getRight(density, LocalLayoutDirection.current)
    val leftInsetPx = WindowInsets.safeDrawing.getLeft(density, LocalLayoutDirection.current)
    val bottomInsetPx = WindowInsets.safeDrawing.getBottom(density)

    val additionalPadding = MaterialTheme.spacing.screenHorizontal

    val topInset = with(density) { topInsetPx.toDp() } + additionalPadding
    val rightInset = with(density) { rightInsetPx.toDp() } + additionalPadding
    val leftInset = with(density) { leftInsetPx.toDp() } + additionalPadding
    val bottomInset = with(density) { bottomInsetPx.toDp() } + additionalPadding

    val transitionState = remember { MutableTransitionState(expanded) }

    LaunchedEffect(expanded) {
        transitionState.targetState = expanded
    }

    val transition = rememberTransition(transitionState, label = "enter/out")

    val dialogAlpha by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 250) },
        label = "dialogAlpha"
    ) { state ->
        if (state) 1f else 0f
    }

    val contentAlpha by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 250, delayMillis = 100) },
        label = "contentAlpha"
    ) { state ->
        if (state) 1f else 0f
    }

    if (expanded || transitionState.currentState) {
        val isDarkTheme = isSystemInDarkTheme()
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                decorFitsSystemWindows = false
            )
        ) {
            val haptic = LocalHapticFeedback.current

            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let { window ->
                    window.setWindowAnimations(0)
                    window.setDimAmount(0f)
                    window.setBackgroundBlurRadius(0)
                    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !isDarkTheme
                    controller.isAppearanceLightNavigationBars = !isDarkTheme
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onDismiss)
                    .graphicsLayer {
                        this.alpha = dialogAlpha
                    }
                    .hazeEffect(
                        state = hazeState,
                        style = HazeMaterials.thin()
                    )
                    .padding(
                        top = topInset,
                        bottom = bottomInset,
                        start = leftInset,
                        end = rightInset
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            this.alpha = contentAlpha
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                        modifier = Modifier.weight(1f, fill = true)
                    ) {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onAddCard()
                                onDismiss()
                            },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                        ) {
                            Icon(
                                imageVector = AddIco,
                                contentDescription = null,
                                modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                            )
                        }

                        Text(
                            text = stringResource(R.string.Create),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                        modifier = Modifier.weight(1f, fill = true)
                    ) {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onPickCard()
                                onDismiss()
                            },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                        ) {
                            Icon(
                                imageVector = FolderIco,
                                contentDescription = null,
                                modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                            )
                        }

                        Text(
                            text = stringResource(R.string.Pick),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }
    }
}