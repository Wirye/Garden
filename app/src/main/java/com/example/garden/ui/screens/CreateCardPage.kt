package com.example.garden.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.ResultKeys
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.CardSize
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.PlayListType
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.ui.components.AppAsyncImage
import com.example.garden.ui.components.AsyncImageWithAddPlaceholder
import com.example.garden.ui.components.CardChoice
import com.example.garden.ui.components.CardPreview
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.DialogWithChoice
import com.example.garden.ui.components.DropDownMenuWithBlur
import com.example.garden.ui.components.EpisodeDraft
import com.example.garden.ui.components.GenreEditor
import com.example.garden.ui.components.GenreEditorGenresType
import com.example.garden.ui.components.MusicBrainzCardsSearch
import com.example.garden.ui.components.PopupMenuItem
import com.example.garden.ui.components.SelectableDropDownMenuWithBlur
import com.example.garden.ui.components.ShapesLoadingIndicator
import com.example.garden.ui.components.SmartFilePicker
import com.example.garden.ui.components.YouTubeLinkField
import com.example.garden.ui.components.icons.AddIco
import com.example.garden.ui.components.icons.ChevronForward
import com.example.garden.ui.components.icons.EditIco
import com.example.garden.ui.components.icons.LinkIco
import com.example.garden.ui.components.icons.LinkOffIco
import com.example.garden.ui.components.icons.MoreVertIco
import com.example.garden.ui.components.icons.PauseIco
import com.example.garden.ui.components.icons.PlayArrowFilledIco
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.components.icons.SmartDisplayIco
import com.example.garden.ui.components.rememberFilePicker
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.theme.windowInfo
import com.example.garden.ui.theme.windowSizeClass
import com.example.garden.ui.utils.availableCardTypes
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.bottomSheetAnimateAndDismiss
import com.example.garden.ui.utils.clearFocus
import com.example.garden.ui.utils.dataForModel
import com.example.garden.ui.utils.getAspectRatio
import com.example.garden.ui.utils.getCardWidth
import com.example.garden.ui.utils.getLargeCardWidth
import com.example.garden.ui.utils.toChapterInfo
import com.example.garden.ui.utils.toDraft
import com.example.garden.ui.utils.toEpisodeInfo
import com.example.garden.ui.utils.toObjectData
import com.example.garden.utils.extractTrackBanner
import com.example.garden.utils.extractTrackLyrics
import com.example.garden.utils.getArtistType
import com.example.garden.utils.getElementType
import com.example.garden.utils.getMediaDuration
import com.example.garden.utils.isLocalId
import com.example.garden.utils.saveVideoFrame
import com.example.garden.utils.toLongId
import com.example.garden.utils.toObjectEntity
import com.example.garden.utils.videoLink
import com.example.garden.utils.youTubeVideoId
import com.example.garden.viewmodel.CreateCardViewModel
import com.example.garden.viewmodel.LayersViewModel
import com.example.garden.viewmodel.ListSearchState
import com.example.garden.viewmodel.ObjectLinksViewModel
import com.example.garden.viewmodel.PageWithSearchSaveOutput
import com.example.garden.viewmodel.ResultSenderViewModel
import com.example.garden.viewmodel.SearchViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import android.widget.Toast

@Composable
fun CreateCardPage(
    objectLinksViewModel: ObjectLinksViewModel,
    searchViewModel: SearchViewModel,
    layer: Layer.CreateCardPage,
    layersViewModel: LayersViewModel,
    resultSenderViewModel: ResultSenderViewModel,
    onClose: () -> Unit,
    onCloseAndApply: (ObjectData, Layer.CreateCardPage) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val stateViewModel: CreateCardViewModel = viewModel(
        key = layer.id.toString(), factory = CreateCardViewModel.provideFactory(layer)
    )

    val isEditMode by remember(stateViewModel.state.cardId) { mutableStateOf(stateViewModel.state.cardId != null) }

    LaunchedEffect(stateViewModel, layer) {
        stateViewModel.onUpdate = { updated ->
            layer.name = updated.name
            layer.authorsList = updated.authorsList
            layer.description = updated.description
            layer.image = updated.image
            layer.genreList = updated.genreList
            layer.horizontalVideo = updated.horizontalVideo
            layer.song = updated.song
            layer.episodesList = updated.episodesList
            layer.chaptersList = updated.chaptersList
            layer.cardType = updated.cardType
            layer.carouselType = updated.carouselType
            layer.cardsList = updated.cardsList
            layer.playlistType = updated.playlistType
            layer.artistType = updated.artistType
            layer.anilibriaCardId = updated.anilibriaCardId
            layer.mangadexCardId = updated.mangadexCardId
            layer.musicBrainzCardId = updated.musicBrainzCardId
            layer.lyrics = updated.lyrics
        }
    }

    val focusManager = LocalFocusManager.current

    val context = LocalContext.current

    val player = remember(context) {
        ExoPlayer.Builder(context).build()
    }

    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if (playing) {
            player.play()
        } else {
            player.pause()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                playing = false
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            player.stop()
            player.release()
            lifecycleOwner.lifecycle.removeObserver(observer)
            searchViewModel.clearArtistsSearch()
        }
    }

    val currentSong = stateViewModel.state.song

    LaunchedEffect(currentSong) {
        playing = false
        val mediaUri: String? = when (currentSong) {
            is LinkData.Device -> currentSong.path.takeIf { it.isNotBlank() }
            // поток с YouTube умеет только сам плеер
            is LinkData.Url -> currentSong.url.takeIf { it.isNotBlank() && it.youTubeVideoId() == null }
            else -> null
        }

        if (mediaUri != null) {
            try {
                player.setMediaItem(MediaItem.fromUri(mediaUri))
                player.prepare()
            } catch (_: Exception) {
            }
        } else {
            player.clearMediaItems()
        }
    }

    LaunchedEffect(stateViewModel.state.artistType) {
        if (stateViewModel.state.artistType == null && stateViewModel.state.cardType.getArtistType() != null) {
            stateViewModel.update {
                copy(
                    artistType = stateViewModel.state.cardType.getArtistType()
                )
            }
        }
    }

    val artistSearchFlow =
        searchViewModel.searchArtistsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val currentPendingEditEpisodesKey: MutableState<String?> = remember { mutableStateOf(null) }
    val currentPendingEditChaptersKey: MutableState<String?> = remember { mutableStateOf(null) }

    val onEditEpisodes: (String) -> Unit = { key ->
        currentPendingEditEpisodesKey.value = key

        val currentEpisodes = stateViewModel.state.episodesList

        layersViewModel.openLayer(
            layer = Layer.PageWithSearch(
                startsInfo = PageWithSearchInput(
                    items = currentEpisodes.map { it.toDraft() },
                    initType = PageWithSearchItemsDefaults.BaseEpisode
                ),
                key = key
            )
        )
    }

    val onEditChapters: (String) -> Unit = { key ->
        currentPendingEditChaptersKey.value = key
        val currentChapters = stateViewModel.state.chaptersList

        layersViewModel.openLayer(
            layer = Layer.PageWithSearch(
                startsInfo = PageWithSearchInput(
                    items = currentChapters.map { it.toDraft() },
                    initType = PageWithSearchItemsDefaults.BaseChapter
                ),
                key = key
            )
        )
    }

    val lyricsResultKey: MutableState<String?> = rememberSaveable { mutableStateOf(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .blockGestures()
            .clearFocus(focusManager)
            .background(MaterialTheme.colorScheme.background)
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

        val width = MaterialTheme.windowInfo.widthDp
        val spacing = MaterialTheme.spacing.medium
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
            } else if (width - CardSize.MEDIUM.getCardWidth(
                    windowWidthClass.getLargeCardWidth(width)
                ) - spacing - minInputWidth >= 0.dp
            ) {
                CardSize.MEDIUM.getCardWidth(windowWidthClass.getLargeCardWidth(width))
            } else {
                CardSize.SMALL.getCardWidth(windowWidthClass.getLargeCardWidth(width))
            }
        }

        val isBannerIsSingle = remember(
            bannerWidth,
            spacing,
            width
        ) { width - bannerWidth - spacing - minInputWidth < 0.dp }
        val isDescriptionInOneLineWithName =
            remember(bannerWidth, windowWidthClass, windowHeightClass, width) {
                (width - bannerWidth - spacing * 2 - minInputWidth >= minInputWidth) &&
                        windowWidthClass != WindowWidthSizeClass.Compact &&
                        windowHeightClass != WindowHeightSizeClass.Compact
            }
        val isDescriptionExists = remember(stateViewModel, stateViewModel.state.cardType) {
            (stateViewModel.state.cardType == ElementType.AnimeCard || stateViewModel.state.cardType == ElementType.MangaCard)
        }

        val nameState = rememberTextFieldState(initialText = stateViewModel.state.name)
        val authorState =
            rememberTextFieldState(initialText = stateViewModel.authorsText)
        val descriptionState =
            rememberTextFieldState(initialText = stateViewModel.state.description)

        LaunchedEffect(nameState) {
            snapshotFlow {
                nameState.text.toString()
            }.distinctUntilChanged()
                .collect { text ->
                    stateViewModel.update {
                        copy(name = text)
                    }
                }
        }

        LaunchedEffect(authorState) {
            snapshotFlow {
                authorState.text.toString()
            }.distinctUntilChanged()
                .collect { stateViewModel.updateAuthors(it) }
        }

        LaunchedEffect(descriptionState) {
            snapshotFlow {
                descriptionState.text.toString()
            }.distinctUntilChanged()
                .collect { text ->
                    stateViewModel.update {
                        copy(description = text)
                    }
                }
        }

        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = stateViewModel.state.firstElementPosition,
            initialFirstVisibleItemScrollOffset = 0
        )

        LaunchedEffect(listState) {
            snapshotFlow {
                val firstVisibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                firstVisibleItem?.index
            }.distinctUntilChanged()
                .filterNotNull()
                .collect { holderIndex ->
                    layer.firstElementPosition = holderIndex
                }
        }

        val isBannerImageChangeDialogExpanded = remember { mutableStateOf(false) }

        var isLinkSheetVisible by rememberSaveable { mutableStateOf(false) }

        val openBannerImagePicker = rememberFilePicker(
            mimeTypes = arrayOf("image/*")
        ) { uri ->
            if (uri != null) {
                stateViewModel.update {
                    copy(
                        image = ImageData.Device(uri.toString())
                    )
                }
            }
        }

        SmartFilePicker(
            expanded = isBannerImageChangeDialogExpanded.value,
            onDismiss = { isBannerImageChangeDialogExpanded.value = false },
            onFileDelete = {
                isBannerImageChangeDialogExpanded.value = false
                stateViewModel.update {
                    copy(
                        image = null
                    )
                }
            },
            onFileChange = {
                isBannerImageChangeDialogExpanded.value = false
                openBannerImagePicker()
            },
            hazeState = LocalHazeLayers.current.mainScreen
        )

        val bannerShape =
            if (stateViewModel.state.cardType != ElementType.ArtistCard) MaterialTheme.shapes.medium else CircleShape

        val replaceFieldsWithLinkingCard = {
            val obj = stateViewModel.tempLinkingObject
            if (obj != null) {
                val name = obj.name.takeIf { it.isNotBlank() } ?: stateViewModel.state.name

                val author = when (obj) {
                    is ObjectData.Card.Music -> obj.authors
                    is ObjectData.Card.Album -> obj.authors
                    else -> listOf(obj.author)
                }

                val description = when (obj) {
                    is ObjectData.Card.Anime -> obj.description
                    is ObjectData.Card.Manga -> obj.description
                    else -> stateViewModel.state.description
                }

                stateViewModel.update {
                    copy(
                        name = name,
                        image = obj.image.takeIf { it != ImageData.Url("") }
                            ?: stateViewModel.state.image,
                        authorsList = author,
                        description = description,
                        genreList = obj.genre.ifEmpty { stateViewModel.state.genreList },
                        // ссылка из MusicBrainz не заменяет то, что уже выбрал пользователь
                        song = stateViewModel.state.song ?: (obj as? ObjectData.Card.Music)?.song
                    )
                }

                nameState.setTextAndPlaceCursorAtEnd(name)
                authorState.setTextAndPlaceCursorAtEnd(stateViewModel.authorsText)
                descriptionState.setTextAndPlaceCursorAtEnd(description)
            }
        }

        var isEditFieldsWithLinkingObjectIsExpanded by remember { mutableStateOf(false) }
        if (isEditFieldsWithLinkingObjectIsExpanded) {
            DialogWithChoice(
                title = stringResource(R.string.replaceFields),
                message = stringResource(R.string.replaceFieldsMessage),
                confirmButtonTitle = stringResource(R.string.replace),
                dismissButtonTitle = stringResource(R.string.Cancel),
                onDismiss = {
                    isEditFieldsWithLinkingObjectIsExpanded = false
                },
                onConfirm = {
                    isEditFieldsWithLinkingObjectIsExpanded = false
                    replaceFieldsWithLinkingCard()
                }
            )
        }

        var isLinkCardChoiceExpanded by remember { mutableStateOf(false) }
        if (isLinkCardChoiceExpanded) {
            when (stateViewModel.state.cardType) {
                ElementType.AnimeCard -> AniLibriaCardsSearch(
                    initCard = stateViewModel.tempLinkingObject.takeIf { it is ObjectData.Card.Anime } as? ObjectData.Card.Anime,
                    searchViewModel = searchViewModel,
                    onSave = {
                        stateViewModel.update {
                            copy(
                                anilibriaCardId = it.anilibriaCardId
                            )
                        }

                        stateViewModel.tempLinkingObject = it

                        isEditFieldsWithLinkingObjectIsExpanded = true
                    },
                    onDismiss = { isLinkCardChoiceExpanded = false }
                )

                ElementType.MangaCard -> MangaDexCardsSearch(
                    initCard = stateViewModel.tempLinkingObject.takeIf { it is ObjectData.Card.Manga } as? ObjectData.Card.Manga,
                    searchViewModel = searchViewModel,
                    onSave = {
                        stateViewModel.update {
                            copy(
                                mangadexCardId = it.mangadexCardId
                            )
                        }

                        stateViewModel.tempLinkingObject = it

                        isEditFieldsWithLinkingObjectIsExpanded = true
                    },
                    onDismiss = { isLinkCardChoiceExpanded = false }
                )

                ElementType.MusicCard, ElementType.AlbumCard, ElementType.ArtistCard -> MusicBrainzCardsSearch(
                    elementType = stateViewModel.state.cardType,
                    initCard = stateViewModel.tempLinkingObject
                        ?.takeIf { it.getElementType() == stateViewModel.state.cardType },
                    searchViewModel = searchViewModel,
                    onSave = {
                        stateViewModel.update {
                            copy(
                                musicBrainzCardId = it.externalId
                            )
                        }

                        stateViewModel.tempLinkingObject = it

                        isEditFieldsWithLinkingObjectIsExpanded = true
                    },
                    onDismiss = { isLinkCardChoiceExpanded = false }
                )

                else -> {}
            }
        }

        var isLinkTargetIdChoiceExpanded by remember { mutableStateOf(false) }

        SmartFilePicker(
            expanded = isLinkTargetIdChoiceExpanded,
            onDismiss = { isLinkTargetIdChoiceExpanded = false },
            onFileDelete = {
                stateViewModel.update {
                    copy(
                        linkTargetObjId = null
                    )
                }
            },
            onFileChange = { isLinkSheetVisible = true },
            hazeState = LocalHazeLayers.current.mainScreen
        )

        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(spacing),
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                bottom = MaterialTheme.spacing.extraLarge +
                        MaterialTheme.dimens.minButtonHeight + bottomInset,
                start = MaterialTheme.spacing.screenHorizontal + leftInset,
                end = MaterialTheme.spacing.screenHorizontal + rightInset
            )
        ) {
            item("topBarSpacer") {
                Spacer(modifier = Modifier.height(topInset + MaterialTheme.spacing.screenHorizontal - spacing))
            }

            item("topBarText") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.size(MaterialTheme.dimens.minButtonHeight))

                    val isCardTypeSelectMenuOpened = remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable(
                                    onClick = {
                                        focusManager.clearFocus()
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        isCardTypeSelectMenuOpened.value = true
                                    }
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.creatingCard),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false
                            )
                            Icon(
                                imageVector = ChevronForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(MaterialTheme.dimens.iconLarge)
                                    .rotate(90f)
                            )
                        }

                        val availableCardTypes = remember(stateViewModel.state.carouselType) {
                            mutableStateOf(
                                if (!isEditMode) stateViewModel.state.carouselType.availableCardTypes() else listOf(
                                    stateViewModel.state.cardType
                                )
                            )
                        }

                        val selectedIndex =
                            remember(stateViewModel.state.cardType, availableCardTypes) {
                                if (availableCardTypes.value.indexOf(stateViewModel.state.cardType) != -1) {
                                    availableCardTypes.value.indexOf(stateViewModel.state.cardType)
                                } else {
                                    0
                                }
                            }

                        SelectableDropDownMenuWithBlur(
                            expanded = { isCardTypeSelectMenuOpened.value },
                            onDismissRequest = { isCardTypeSelectMenuOpened.value = false },
                            hazeState = LocalHazeLayers.current.mainScreen,
                            selectedIndex = selectedIndex,
                            onSelect = {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                stateViewModel.update { copy(cardType = availableCardTypes.value[it]) }
                            },
                            items = availableCardTypes.value.map { stringResource(it.displayNameId) }
                        )
                    }


                    Spacer(modifier = Modifier.size(MaterialTheme.dimens.minButtonHeight))
                }
            }

            if (isBannerIsSingle) {
                item("banner") {
                    AsyncImageWithAddPlaceholder(
                        model = stateViewModel.state.image?.dataForModel(),
                        shape = bannerShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(stateViewModel.state.cardType.getAspectRatio())
                            .clickable(onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                isBannerImageChangeDialogExpanded.value = true
                            })
                    )
                }
            }

            item("baseSettings") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.height(IntrinsicSize.Max)
                ) {
                    val bannerHeightState = remember { mutableStateOf(0.dp) }
                    if (!isBannerIsSingle) {
                        AsyncImageWithAddPlaceholder(
                            model = stateViewModel.state.image?.dataForModel(),
                            shape = bannerShape,
                            modifier = Modifier
                                .width(bannerWidth)
                                .aspectRatio(stateViewModel.state.cardType.getAspectRatio())
                                .clickable(onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    isBannerImageChangeDialogExpanded.value = true
                                })
                        )
                    }

                    val columnHeightState = remember { mutableStateOf(0.dp) }

                    Column(
                        modifier = Modifier
                            .widthIn(minInputWidth, maxInputWidth)
                            .weight(1f, fill = true),
                        verticalArrangement = Arrangement.spacedBy(spacing)
                    ) {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            state = nameState,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            placeholder = {
                                Text(
                                    text = stringResource(
                                        if (stateViewModel.state.cardType != ElementType.ArtistCard &&
                                            stateViewModel.state.artistType != ArtistType.Music &&
                                            stateViewModel.state.artistType != ArtistType.Manga
                                        ) {
                                            R.string.title
                                        } else {
                                            R.string.name
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            contentPadding = PaddingValues(MaterialTheme.spacing.small),
                            lineLimits = TextFieldLineLimits.SingleLine
                        )

                        if (stateViewModel.state.cardType != ElementType.ArtistCard) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                OutlinedTextField(
                                    modifier = Modifier.fillMaxWidth(),
                                    state = authorState,
                                    shape = MaterialTheme.shapes.medium,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ),
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    placeholder = {
                                        Text(
                                            text = stringResource(
                                                when (stateViewModel.state.cardType) {
                                                    ElementType.MusicCard -> R.string.authors
                                                    ElementType.AnimeCard -> R.string.studio
                                                    else -> R.string.author
                                                }
                                            ),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    contentPadding = PaddingValues(MaterialTheme.spacing.small),
                                    lineLimits = TextFieldLineLimits.SingleLine
                                )

                                if (stateViewModel.state.cardType == ElementType.MusicCard) {
                                    Text(
                                        text = stringResource(R.string.ListTheAuthorsSeparatedByCommas),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                var currentAuthorId by remember { mutableIntStateOf(0) }
                                LaunchedEffect(
                                    stateViewModel.state.authorsList,
                                    authorState.selection
                                ) {
                                    if (stateViewModel.state.authorsList.isNotEmpty()) {
                                        val cursor = authorState.selection.start
                                        val authors = stateViewModel.state.authorsList.map { parseArtistRef(it).name }

                                        var currentCursor = authors[0].length + 1
                                        var currentAuthor = authors[0]
                                        for (i in 0 until authors.size - 1) {
                                            if (cursor < currentCursor) {
                                                break
                                            } else {
                                                currentCursor += currentAuthor.length + 1
                                                currentAuthor = authors[i + 1]
                                            }
                                        }

                                        currentAuthorId = authors.indexOf(currentAuthor)

                                        searchViewModel.searchArtists(
                                            currentAuthor,
                                            listOf(
                                                stateViewModel.state.artistType ?: ArtistType.Music
                                            )
                                        )
                                    }
                                }

                                ArtistSearch(
                                    artistsFlow = artistSearchFlow.value.map { it.name },
                                    onArtistChange = { newAuthor ->
                                        stateViewModel.update {
                                            copy(
                                                authorsList = authorsList.mapIndexed { index, string ->
                                                    if (index == currentAuthorId) newAuthor else string
                                                }
                                            )
                                        }
                                        authorState.setTextAndPlaceCursorAtEnd(stateViewModel.authorsText)
                                    }
                                )
                            }
                        }

                        val isSelected = remember(
                            stateViewModel,
                            stateViewModel.state.genreList
                        ) { stateViewModel.state.genreList.isNotEmpty() }

                        val containerColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            label = "containerColor"
                        )
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            label = "contentColor"
                        )

                        var isBottomSheetOpen by rememberSaveable { mutableStateOf(false) }

                        val genreType = remember(stateViewModel.state.cardType) {
                            mutableStateOf(
                                if (stateViewModel.state.cardType == ElementType.MusicCard) {
                                    GenreEditorGenresType.MUSIC
                                } else {
                                    GenreEditorGenresType.ANIME
                                }
                            )
                        }

                        if (isBottomSheetOpen) {
                            GenreEditor(
                                onDismiss = { isBottomSheetOpen = false },
                                onApply = { newGenres ->
                                    stateViewModel.update { copy(genreList = newGenres) }
                                },
                                initList = stateViewModel.state.genreList,
                                genreType = genreType.value
                            )
                        }

                        if (stateViewModel.state.cardType != ElementType.ArtistCard &&
                            stateViewModel.state.cardType != ElementType.PlaylistCard &&
                            stateViewModel.state.cardType != ElementType.AlbumCard
                        ) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    isBottomSheetOpen = true
                                    focusManager.clearFocus()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = containerColor, contentColor = contentColor
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(
                                        MaterialTheme.spacing.small
                                    )
                                ) {
                                    AnimatedContent(
                                        targetState = isSelected, label = "icon"
                                    ) { isSelected ->
                                        Icon(
                                            imageVector = if (isSelected) EditIco else AddIco,
                                            contentDescription = null,
                                            modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                        )
                                    }

                                    Text(
                                        text = if (isSelected) stringResource(R.string.editGenres) else stringResource(
                                            R.string.selectGenres
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                            }
                        }
                    }

                    if (isDescriptionInOneLineWithName && isDescriptionExists) {
                        OutlinedTextField(
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier
                                .weight(1f, fill = true)
                                .widthIn(minInputWidth, maxInputWidth)
                                .then(
                                    if (bannerHeightState.value != 0.dp || columnHeightState.value != 0.dp) {
                                        Modifier.height(
                                            max(
                                                bannerHeightState.value,
                                                columnHeightState.value
                                            )
                                        )
                                    } else {
                                        Modifier
                                    }
                                ),
                            state = descriptionState,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.description),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            contentPadding = PaddingValues(MaterialTheme.spacing.small),
                        )
                    }
                }
            }

            if (!isDescriptionInOneLineWithName && isDescriptionExists) {
                item("description") {
                    OutlinedTextField(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(minInputWidth, maxInputWidth)
                            .aspectRatio(16f / 9f),
                        state = descriptionState,
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.description),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        contentPadding = PaddingValues(MaterialTheme.spacing.small),
                    )
                }
            }

            item("contentSettings") {
                when (stateViewModel.state.cardType) {
                    ElementType.AnimeCard -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                focusManager.clearFocus()
                                onEditEpisodes(ResultKeys.getPageWithSearchKey())
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(
                                    MaterialTheme.spacing.small
                                )
                            ) {
                                Icon(
                                    imageVector = EditIco,
                                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                    contentDescription = null
                                )
                                Text(
                                    text = stringResource(R.string.editEpisodes),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f, fill = false),
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    ElementType.MangaCard -> {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                focusManager.clearFocus()
                                onEditChapters(ResultKeys.getPageWithSearchKey())
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(
                                    MaterialTheme.spacing.small
                                )
                            ) {
                                Icon(
                                    imageVector = EditIco,
                                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                    contentDescription = null
                                )
                                Text(
                                    text = stringResource(R.string.editChapters),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }

                    ElementType.MusicCard -> {
                        val isHorizontalVideoChangeDialogExpanded =
                            remember { mutableStateOf(false) }

                        val openHorizontalVideoPicker = rememberFilePicker(
                            mimeTypes = arrayOf("video/*")
                        ) { uri ->
                            if (uri != null) {
                                stateViewModel.update {
                                    copy(
                                        horizontalVideo = LinkData.Device(
                                            path = uri.toString()
                                        )
                                    )
                                }
                            }
                        }

                        SmartFilePicker(
                            expanded = isHorizontalVideoChangeDialogExpanded.value,
                            onDismiss = { isHorizontalVideoChangeDialogExpanded.value = false },
                            onFileDelete = {
                                isHorizontalVideoChangeDialogExpanded.value = false
                                stateViewModel.update {
                                    copy(horizontalVideo = null)
                                }
                            },
                            onFileChange = {
                                isHorizontalVideoChangeDialogExpanded.value = false
                                openHorizontalVideoPicker()
                            },
                            hazeState = LocalHazeLayers.current.mainScreen
                        )

                        val isSongChangeDialogExpanded = remember { mutableStateOf(false) }

                        val scope = rememberCoroutineScope()
                        val bannerFromFile: MutableState<ImageData?> =
                            remember { mutableStateOf(null) }
                        val lyricsFromFile: MutableState<String?> =
                            remember { mutableStateOf(null) }
                        val songDuration: MutableState<Long?> = remember { mutableStateOf(null) }
                        LaunchedEffect(stateViewModel.state.song) {
                            scope.launch {
                                val track = stateViewModel.state.song
                                if (track != null && track is LinkData.Device) {
                                    bannerFromFile.value =
                                        extractTrackBanner(context = context, track = track)
                                    lyricsFromFile.value =
                                        extractTrackLyrics(context = context, track = track)
                                    songDuration.value = context.getMediaDuration(track.path)
                                }
                            }
                        }

                        val isLyricsReplaceDialogExpanded = remember { mutableStateOf(false) }
                        if (isLyricsReplaceDialogExpanded.value && lyricsFromFile.value != null) {
                            DialogWithChoice(
                                title = stringResource(R.string.pickLyricsFromFile),
                                message = stringResource(R.string.currentLyricsWillBeRemoved),
                                confirmButtonTitle = stringResource(R.string.yes),
                                dismissButtonTitle = stringResource(R.string.no),
                                onDismiss = {
                                    isLyricsReplaceDialogExpanded.value = false
                                },
                                onConfirm = {
                                    isLyricsReplaceDialogExpanded.value = false
                                    stateViewModel.update {
                                        copy(
                                            lyrics = lyricsFromFile.value
                                        )
                                    }
                                }
                            )
                        }

                        val isBannerReplaceDialogExpanded = remember { mutableStateOf(false) }
                        if (isBannerReplaceDialogExpanded.value && bannerFromFile.value != null) {
                            DialogWithChoice(
                                title = stringResource(R.string.pickBannerFromFile),
                                message = stringResource(R.string.currentBannerWillBeRemoved),
                                confirmButtonTitle = stringResource(R.string.yes),
                                dismissButtonTitle = stringResource(R.string.no),
                                onDismiss = {
                                    isBannerReplaceDialogExpanded.value = false
                                    isLyricsReplaceDialogExpanded.value = true
                                },
                                onConfirm = {
                                    isBannerReplaceDialogExpanded.value = false
                                    isLyricsReplaceDialogExpanded.value = true
                                    stateViewModel.update {
                                        copy(
                                            image = bannerFromFile.value
                                        )
                                    }
                                }
                            )
                        }

                        val openSongPicker = rememberFilePicker(
                            mimeTypes = arrayOf("audio/*")
                        ) { uri ->
                            if (uri != null) {
                                stateViewModel.update {
                                    copy(
                                        song = LinkData.Device(
                                            path = uri.toString()
                                        )
                                    )
                                }
                                isBannerReplaceDialogExpanded.value = true
                            }
                        }

                        SmartFilePicker(
                            expanded = isSongChangeDialogExpanded.value,
                            onDismiss = { isSongChangeDialogExpanded.value = false },
                            onFileDelete = {
                                isSongChangeDialogExpanded.value = false
                                stateViewModel.update {
                                    copy(song = null)
                                }
                            },
                            onFileChange = {
                                isSongChangeDialogExpanded.value = false
                                openSongPicker()
                            },
                            hazeState = LocalHazeLayers.current.mainScreen
                        )

                        val isSelected = remember(stateViewModel, stateViewModel.state.song) {
                            mutableStateOf(stateViewModel.state.song != null)
                        }

                        val backgroundColor by animateColorAsState(
                            targetValue = if (isSelected.value) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                            animationSpec = tween(durationMillis = 300),
                            label = "backgroundColor"
                        )

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(backgroundColor)
                                    .animateContentSize(animationSpec = tween(300))
                                    .padding(if (isSelected.value) MaterialTheme.spacing.medium else 0.dp),
                                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
                                ) {
                                    Button(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                            focusManager.clearFocus()
                                            isSongChangeDialogExpanded.value = true
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        contentPadding = PaddingValues(MaterialTheme.spacing.medium),
                                        modifier = Modifier.weight(1f, fill = true)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(
                                                MaterialTheme.spacing.small
                                            )
                                        ) {
                                            AnimatedContent(
                                                targetState = isSelected, label = "icon"
                                            ) { isSelected ->
                                                Icon(
                                                    imageVector = if (isSelected.value) EditIco else AddIco,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                                )
                                            }
                                            Text(
                                                text = if (isSelected.value) stringResource(
                                                    R.string.changeSong
                                                ) else stringResource(R.string.selectSong),
                                                style = MaterialTheme.typography.labelLarge,
                                                modifier = Modifier.weight(1f, fill = false),
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isSelected.value && stateViewModel.state.song.youTubeVideoId() == null,
                                        enter = fadeIn(tween(300)) + expandHorizontally(
                                            tween(
                                                300
                                            )
                                        ),
                                        exit = fadeOut(tween(200)) + shrinkHorizontally(
                                            tween(
                                                200
                                            )
                                        )
                                    ) {
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                focusManager.clearFocus()
                                                playing = !playing
                                            },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(
                                                    MaterialTheme.spacing.small
                                                )
                                            ) {
                                                AnimatedContent(
                                                    targetState = playing, label = "icon"
                                                ) { isSongPlaying ->
                                                    Icon(
                                                        imageVector = if (isSongPlaying) PauseIco else PlayArrowFilledIco,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                AnimatedVisibility(
                                    visible = isSelected.value,
                                    enter = fadeIn(
                                        tween(
                                            300,
                                            delayMillis = 100
                                        )
                                    ) + expandVertically(tween(300)),
                                    exit = fadeOut(tween(150)) + shrinkVertically(tween(150))
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
                                    ) {
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                focusManager.clearFocus()
                                                isHorizontalVideoChangeDialogExpanded.value =
                                                    true
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            contentPadding = PaddingValues(MaterialTheme.spacing.large)
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(
                                                    MaterialTheme.spacing.small
                                                ),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                AnimatedContent(
                                                    targetState = stateViewModel.state.horizontalVideo != null,
                                                    label = "icon"
                                                ) { state ->
                                                    Icon(
                                                        imageVector = if (state) EditIco else AddIco,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                                    )
                                                }

                                                Text(
                                                    text = stringResource(R.string.HorizontalVideo),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                focusManager.clearFocus()
                                                val key = ResultKeys.getLyricsEditorEditKey()
                                                lyricsResultKey.value = key
                                                layersViewModel.openLayer(
                                                    Layer.LyricsEditor(
                                                        resultKey = key,
                                                        lyrics = stateViewModel.state.lyrics,
                                                        name = stateViewModel.state.name,
                                                        authors = stateViewModel.state.authorsList,
                                                        fileUri = (stateViewModel.state.song as? LinkData.Device)?.path
                                                    )
                                                )
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            ),
                                            contentPadding = PaddingValues(MaterialTheme.spacing.large)
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(
                                                    MaterialTheme.spacing.small
                                                ),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                AnimatedContent(
                                                    targetState = stateViewModel.state.lyrics != null,
                                                    label = "icon"
                                                ) { state ->
                                                    Icon(
                                                        imageVector = if (state) EditIco else AddIco,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                                    )
                                                }

                                                Text(
                                                    text = stringResource(R.string.lyrics),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ElementType.PlaylistCard -> {
                        var isCardsChoiceOpen by rememberSaveable { mutableStateOf(false) }
                        if (isCardsChoiceOpen) {
                            CardChoice(
                                searchViewModel = searchViewModel,
                                isSingleChoice = false,
                                onDismiss = { isCardsChoiceOpen = false },
                                cardTypes = stateViewModel.state.playlistType.availableCardTypes(),
                                initCardsList = stateViewModel.state.cardsList,
                                onApply = {
                                    stateViewModel.update {
                                        copy(cardsList = it)
                                    }
                                }
                            )
                        }

                        var isChangePlayListTypeOpen by rememberSaveable { mutableStateOf(false) }
                        if (isChangePlayListTypeOpen) {
                            PlayListTypeChoice(
                                onDismiss = { isChangePlayListTypeOpen = false },
                                initType = stateViewModel.state.playlistType,
                                onApply = {
                                    if (
                                        (stateViewModel.state.playlistType == PlayListType.Anime && (it == PlayListType.Manga || it == PlayListType.Music)) ||
                                        (stateViewModel.state.playlistType == PlayListType.Manga && (it == PlayListType.Anime || it == PlayListType.Music)) ||
                                        (stateViewModel.state.playlistType == PlayListType.Music && it != PlayListType.Music) ||
                                        (stateViewModel.state.playlistType == PlayListType.AnimeNManga && it == PlayListType.Music)
                                    ) {
                                        stateViewModel.update {
                                            copy(cardsList = emptyList())
                                        }
                                    }
                                    stateViewModel.update { copy(playlistType = it) }
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Column(
                                modifier = Modifier.padding(MaterialTheme.spacing.medium),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
                            ) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        focusManager.clearFocus()
                                        isChangePlayListTypeOpen = true
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(
                                            MaterialTheme.spacing.small
                                        )
                                    ) {
                                        Icon(
                                            imageVector = EditIco,
                                            modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                            contentDescription = null
                                        )
                                        Text(
                                            text = stringResource(R.string.changePlayListType),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        focusManager.clearFocus()
                                        isCardsChoiceOpen = true
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(
                                            MaterialTheme.spacing.small
                                        )
                                    ) {
                                        Icon(
                                            imageVector = EditIco,
                                            modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                            contentDescription = null
                                        )
                                        Text(
                                            text = stringResource(R.string.editContent),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ElementType.ArtistCard -> {
                        var isChangeArtistTypeOpen by rememberSaveable { mutableStateOf(false) }
                        if (isChangeArtistTypeOpen) {
                            ArtistTypeChoice(
                                onDismiss = { isChangeArtistTypeOpen = false },
                                initType = stateViewModel.state.artistType ?: ArtistType.Music,
                                onApply = {
                                    stateViewModel.update { copy(artistType = it) }
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Column(
                                modifier = Modifier.padding(MaterialTheme.spacing.medium),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
                            ) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        focusManager.clearFocus()
                                        isChangeArtistTypeOpen = true
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(
                                            MaterialTheme.spacing.small
                                        )
                                    ) {
                                        Icon(
                                            imageVector = EditIco,
                                            modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                            contentDescription = null
                                        )
                                        Text(
                                            text = stringResource(R.string.changeArtistType),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ElementType.AlbumCard -> {
                        var isCardsChoiceOpen by rememberSaveable { mutableStateOf(false) }
                        if (isCardsChoiceOpen) {
                            CardChoice(
                                searchViewModel = searchViewModel,
                                isSingleChoice = false,
                                onDismiss = { isCardsChoiceOpen = false },
                                cardTypes = listOf(ElementType.MusicCard),
                                initCardsList = stateViewModel.state.cardsList,
                                onApply = {
                                    stateViewModel.update {
                                        copy(cardsList = it)
                                    }
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Column(
                                modifier = Modifier.padding(MaterialTheme.spacing.medium),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
                            ) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        focusManager.clearFocus()
                                        isCardsChoiceOpen = true
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    contentPadding = PaddingValues(MaterialTheme.spacing.medium)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(
                                            MaterialTheme.spacing.small
                                        )
                                    ) {
                                        Icon(
                                            imageVector = EditIco,
                                            modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                            contentDescription = null
                                        )
                                        Text(
                                            text = stringResource(R.string.editContent),
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ElementType.Carousel -> {}
                }
            }

            if (stateViewModel.state.cardType == ElementType.MusicCard) {
                item("youTubeLinks") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(minInputWidth, maxInputWidth)
                    ) {
                        YouTubeLinkField(
                            label = stringResource(R.string.youTubeTrackLink),
                            link = stateViewModel.state.song,
                            modifier = Modifier.fillMaxWidth(),
                            onLinkChange = { stateViewModel.update { copy(song = it) } }
                        )

                        YouTubeLinkField(
                            label = stringResource(R.string.youTubeVideoLink),
                            link = stateViewModel.state.horizontalVideo,
                            modifier = Modifier.fillMaxWidth(),
                            onLinkChange = { stateViewModel.update { copy(horizontalVideo = it) } }
                        )

                        stateViewModel.state.videoLink()?.let { video ->
                            CoverFromVideoButton(
                                video = video,
                                modifier = Modifier.padding(top = MaterialTheme.spacing.medium),
                                onCover = { stateViewModel.update { copy(image = it) } }
                            )
                        }
                    }
                }
            }
        }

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
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClose()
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
            val isExtraButtonsMenuOpened = remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = {
                    focusManager.clearFocus()
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    isExtraButtonsMenuOpened.value = true
                }) {
                    Icon(
                        imageVector = MoreVertIco,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                    )
                }

                DropDownMenuWithBlur(
                    expanded = { isExtraButtonsMenuOpened.value },
                    onDismissRequest = { isExtraButtonsMenuOpened.value = false },
                    hazeState = LocalHazeLayers.current.mainScreen
                ) {
                    if (stateViewModel.state.cardType !in listOf(
                            ElementType.PlaylistCard,
                            ElementType.Carousel
                        ) &&
                        // в MusicBrainz есть только музыканты
                        (stateViewModel.state.cardType != ElementType.ArtistCard ||
                                (stateViewModel.state.artistType ?: ArtistType.Music) == ArtistType.Music)
                    ) {
                        PopupMenuItem(
                            text = stringResource(R.string.link),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                isExtraButtonsMenuOpened.value = false
                                isLinkCardChoiceExpanded = true
                            },
                            icon = {
                                AppAsyncImage(
                                    imageData = when (stateViewModel.state.cardType) {
                                        ElementType.AnimeCard -> ImageData.Url("https://www.google.com/s2/favicons?domain=aniliberty.top&sz=128")
                                        ElementType.MangaCard -> ImageData.Url("https://www.google.com/s2/favicons?domain=mangadex.org&sz=128")
                                        else -> ImageData.Url("https://www.google.com/s2/favicons?domain=musicbrainz.org&sz=128")
                                    },
                                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                )
                            }
                        )

                        if (stateViewModel.isLinked) {
                            PopupMenuItem(
                                text = stringResource(R.string.unlink),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    isExtraButtonsMenuOpened.value = false
                                    stateViewModel.unlink()
                                },
                                icon = {
                                    Icon(
                                        imageVector = LinkOffIco,
                                        contentDescription = null,
                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                    )
                                }
                            )
                        }

                        if (stateViewModel.state.cardType in listOf(
                                ElementType.AnimeCard, ElementType.MangaCard
                            )
                        ) {
                            PopupMenuItem(
                                text = stringResource(R.string.link),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    isExtraButtonsMenuOpened.value = false
                                    isLinkTargetIdChoiceExpanded = true
                                },
                                icon = {
                                    Icon(
                                        imageVector = LinkIco,
                                        contentDescription = null,
                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                                    )
                                }
                            )
                        }
                    } else {
                        PopupMenuItem(
                            text = stringResource(R.string.nothingIsHere),
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                            onClick = {},
                            icon = {}
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        bottom = MaterialTheme.spacing.screenHorizontal + bottomInset,
                        start = MaterialTheme.spacing.screenHorizontal + leftInset,
                        end = MaterialTheme.spacing.screenHorizontal + rightInset
                    )
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        focusManager.clearFocus()
                        onCloseAndApply(
                            stateViewModel.state.toObjectData(),
                            stateViewModel.state
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = CircleShape,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isEditMode) {
                            Icon(
                                imageVector = AddIco,
                                modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                contentDescription = null
                            )
                        }

                        Text(
                            text = stringResource(if (!isEditMode) R.string.addCard else R.string.save),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f, fill = false),
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val cardId = stateViewModel.state.cardId
        val linkTargetObjId by objectLinksViewModel.getLink(if (cardId != null && cardId.isLocalId()) cardId.toLongId() else -1L)
            .collectAsStateWithLifecycle(-1L)
        val exceptionsList by objectLinksViewModel.getInvalidObjectsIds()
            .collectAsStateWithLifecycle(emptyList())

        LaunchedEffect(linkTargetObjId) {
            if (linkTargetObjId != -1L && linkTargetObjId != 0L) {
                stateViewModel.update {
                    copy(
                        linkTargetObjId = linkTargetObjId
                    )
                }
            }
        }

        if (isLinkSheetVisible) {
            CardChoice(
                searchViewModel = searchViewModel,
                isSingleChoice = true,
                cardTypes = listOf(stateViewModel.state.cardType),
                initCardsList = if (linkTargetObjId != -1L) listOf(linkTargetObjId) else emptyList(),
                exceptionsIdsList = exceptionsList + if (cardId != null && cardId.isLocalId()) listOf(
                    cardId.toLongId()
                ) else emptyList(),
                onDismiss = { isLinkSheetVisible = false },
                onApply = {
                    isLinkSheetVisible = false
                    if (it.isNotEmpty()) {
                        stateViewModel.update {
                            copy(
                                linkTargetObjId = it.first()
                            )
                        }
                    }
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        resultSenderViewModel.results.collect { (key, data) ->
            when (key) {
                currentPendingEditEpisodesKey.value -> {
                    val newData = data as? PageWithSearchSaveOutput
                    if (newData != null) {
                        val newEpisodes = newData.items.filterIsInstance<EpisodeDraft>().toList()

                        stateViewModel.update {
                            copy(episodesList = newEpisodes.map {
                                it.toEpisodeInfo()
                            })
                        }
                    }
                    currentPendingEditEpisodesKey.value = null
                }

                currentPendingEditChaptersKey.value -> {
                    val newData = data as? PageWithSearchSaveOutput
                    if (newData != null) {
                        val newChapters = newData.items.filterIsInstance<ChapterDraft>().toList()

                        stateViewModel.update {
                            copy(chaptersList = newChapters.map {
                                it.toChapterInfo()
                            })
                        }
                    }
                    currentPendingEditChaptersKey.value = null
                }

                lyricsResultKey.value -> {
                    val newData = data as? String
                    if (newData != null) {
                        stateViewModel.update {
                            copy(
                                lyrics = newData.ifEmpty { null }
                            )
                        }
                    }
                    lyricsResultKey.value = null
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayListTypeChoice(
    onDismiss: () -> Unit,
    initType: PlayListType,
    onApply: (PlayListType) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val focusManager = LocalFocusManager.current

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val coroutineScope = rememberCoroutineScope()

    val animateAndDismiss: () -> Unit = {
        bottomSheetAnimateAndDismiss(
            coroutineScope = coroutineScope,
            sheetState = sheetState,
            onDismiss = onDismiss
        )
    }

    val playListTypes by remember { mutableStateOf(PlayListType.entries.toList()) }

    var selectedType by remember { mutableStateOf(initType) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Box {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                contentPadding = PaddingValues(bottom = MaterialTheme.spacing.large + MaterialTheme.dimens.minButtonHeight),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
            ) {
                items(
                    count = playListTypes.size,
                    key = { it.toString() },
                    contentType = { "PlayListTypeChoiceItem" }
                ) { index ->
                    val itemText = stringResource(playListTypes[index].displayNameId)
                    val isSelected = selectedType == playListTypes[index]

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                selectedType = playListTypes[index]
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MaterialTheme.spacing.medium)
                        ) {
                            Text(
                                text = itemText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        focusManager.clearFocus()
                        onApply(selectedType)
                        animateAndDismiss()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.apply),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistTypeChoice(
    onDismiss: () -> Unit,
    initType: ArtistType,
    onApply: (ArtistType) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val focusManager = LocalFocusManager.current

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val coroutineScope = rememberCoroutineScope()

    val animateAndDismiss: () -> Unit = {
        bottomSheetAnimateAndDismiss(
            coroutineScope = coroutineScope,
            sheetState = sheetState,
            onDismiss = onDismiss
        )
    }

    val artistTypes by remember { mutableStateOf(ArtistType.entries.toList()) }

    var selectedType by remember { mutableStateOf(initType) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Box {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                contentPadding = PaddingValues(bottom = MaterialTheme.spacing.large + MaterialTheme.dimens.minButtonHeight),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
            ) {
                items(
                    count = artistTypes.size,
                    key = { it.toString() },
                    contentType = { "ArtistTypeChoiceItem" }
                ) { index ->
                    val itemText = stringResource(artistTypes[index].displayNameId)
                    val isSelected = selectedType == artistTypes[index]

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                selectedType = artistTypes[index]
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MaterialTheme.spacing.medium)
                        ) {
                            Text(
                                text = itemText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        focusManager.clearFocus()
                        onApply(selectedType)
                        animateAndDismiss()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.apply),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistSearch(
    artistsFlow: List<String>,
    onArtistChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
    ) {
        artistsFlow.forEach { artist ->
            SuggestionChip(
                label = {
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                onClick = {
                    onArtistChange(artist)
                },
                shape = MaterialTheme.shapes.small,
                colors = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AniLibriaCardsSearch(
    initCard: ObjectData.Card.Anime? = null,
    searchViewModel: SearchViewModel,
    onSave: (ObjectData.Card.Anime) -> Unit,
    onDismiss: () -> Unit
) {
    val searchState = rememberTextFieldState()

    val searchResults =
        searchViewModel.linkingAniLibriaSearchFlow.collectAsStateWithLifecycle(ListSearchState.Loading).value.apply {
            if (this is ListSearchState.Success) {
                this.items.filter { it.info is ObjectData.Card.Anime }
            }
        }

    LaunchedEffect(searchState.text) {
        if (searchState.text.length >= 3) {
            searchViewModel.linkingSearch(searchState.text.toString().trim())
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    val animateAndDismiss = {
        bottomSheetAnimateAndDismiss(coroutineScope, sheetState, onDismiss)
        searchViewModel.clearLinkingSearch()
    }

    var selectedCard by remember { mutableStateOf(initCard) }

    ModalBottomSheet(
        onDismissRequest = {
            onDismiss()
            searchViewModel.clearLinkingSearch()
        },
        sheetState = sheetState
    ) {
        val haptic = LocalHapticFeedback.current
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val coroutineScope = rememberCoroutineScope()
        var isLoading by remember { mutableStateOf(false) }

        val saveCard = {
            coroutineScope.launch {
                val selectedCard = selectedCard ?: return@launch
                isLoading = true

                val result =
                    selectedCard.anilibriaCardId?.let { searchViewModel.getAniLibriaRelease(it) }
                        ?: return@launch

                result.onSuccess { title ->
                    isLoading = false
                    val entity =
                        title.toObjectEntity(position = 0, sourceType = EntitySourceType.Web)
                    val card = entity.info as? ObjectData.Card.Anime ?: return@onSuccess
                    animateAndDismiss()
                    onSave(card)
                }

                result.onFailure {
                    isLoading = false
                    animateAndDismiss()
                    onSave(selectedCard)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .blockGestures()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = stringResource(R.string.SelectCard_action),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    state = searchState,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.Search),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = SearchIco,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                        )
                    },
                    onKeyboardAction = { _ ->
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    lineLimits = TextFieldLineLimits.SingleLine
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(bottom = MaterialTheme.dimens.minButtonHeight + MaterialTheme.spacing.medium)
                    ) {
                        when (searchResults) {
                            is ListSearchState.Success -> {
                                items(
                                    count = (searchResults.items.size),
                                    key = { it.toString() },
                                    contentType = { "AniLibriaCardSearchItem" }
                                ) { index ->
                                    val entity =
                                        searchResults.items[index]

                                    val card = entity.info as? ObjectData.Card.Anime

                                    if (card?.anilibriaCardId != null) {
                                        val isSelected =
                                            card.anilibriaCardId == (selectedCard?.anilibriaCardId
                                                ?: -10L)

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MaterialTheme.shapes.medium)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                    selectedCard = card
                                                }
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                                )
                                        ) {
                                            CardPreview(isSupportDragging = false, card = card)
                                        }
                                    }
                                }
                            }

                            is ListSearchState.Loading -> {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                MaterialTheme.colorScheme.secondaryContainer.copy(
                                                    alpha = 0.5f
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ShapesLoadingIndicator()
                                    }
                                }
                            }

                            is ListSearchState.Empty, is ListSearchState.Idle -> {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.nothingIsHere),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.38f
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = selectedCard != null && !isLoading,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            selectedCard?.let { saveCard() }
                        },
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = MaterialTheme.dimens.strokeThick
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.apply),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MangaDexCardsSearch(
    initCard: ObjectData.Card.Manga? = null,
    searchViewModel: SearchViewModel,
    onSave: (ObjectData.Card.Manga) -> Unit,
    onDismiss: () -> Unit
) {
    val searchState = rememberTextFieldState()

    val searchResults =
        searchViewModel.linkingMangaDexSearchFlow.collectAsStateWithLifecycle(ListSearchState.Loading).value.apply {
            if (this is ListSearchState.Success) {
                this.items.filter { it.info is ObjectData.Card.Manga }
            }
        }

    LaunchedEffect(searchState.text) {
        if (searchState.text.length >= 3) {
            searchViewModel.linkingSearch(searchState.text.toString().trim())
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    val animateAndDismiss = {
        bottomSheetAnimateAndDismiss(coroutineScope, sheetState, onDismiss)
        searchViewModel.clearLinkingSearch()
    }

    var selectedCard by remember { mutableStateOf(initCard) }

    ModalBottomSheet(
        onDismissRequest = {
            onDismiss()
            searchViewModel.clearLinkingSearch()
        },
        sheetState = sheetState
    ) {
        val haptic = LocalHapticFeedback.current
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val coroutineScope = rememberCoroutineScope()
        var isLoading by remember { mutableStateOf(false) }

        val saveCard = {
            coroutineScope.launch {
                val selectedCard = selectedCard ?: return@launch
                isLoading = true

                val result =
                    selectedCard.mangadexCardId?.let { searchViewModel.getMangaDexRelease(it) }
                        ?: return@launch

                result.onSuccess { title ->
                    isLoading = false
                    val entity =
                        title.toObjectEntity(position = 0, sourceType = EntitySourceType.Web)
                    val card = entity.info as? ObjectData.Card.Manga ?: return@onSuccess
                    animateAndDismiss()
                    onSave(card)
                }

                result.onFailure {
                    isLoading = false
                    animateAndDismiss()
                    onSave(selectedCard)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .blockGestures()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = stringResource(R.string.SelectCard_action),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    state = searchState,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.Search),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = SearchIco,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                        )
                    },
                    onKeyboardAction = { _ ->
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    lineLimits = TextFieldLineLimits.SingleLine
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(bottom = MaterialTheme.dimens.minButtonHeight + MaterialTheme.spacing.medium)
                    ) {
                        when (searchResults) {
                            is ListSearchState.Success -> {
                                items(
                                    count = (searchResults.items.size),
                                    key = { it.toString() },
                                    contentType = { "AniLibriaCardSearchItem" }
                                ) { index ->
                                    val entity =
                                        searchResults.items[index]

                                    val card = entity.info as? ObjectData.Card.Manga

                                    if (card?.mangadexCardId != null) {
                                        val isSelected =
                                            card.mangadexCardId == (selectedCard?.mangadexCardId
                                                ?: -10L)

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MaterialTheme.shapes.medium)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                    selectedCard = card
                                                }
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                                )
                                        ) {
                                            CardPreview(isSupportDragging = false, card = card)
                                        }
                                    }
                                }
                            }

                            is ListSearchState.Loading -> {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                MaterialTheme.colorScheme.secondaryContainer.copy(
                                                    alpha = 0.5f
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ShapesLoadingIndicator()
                                    }
                                }
                            }

                            is ListSearchState.Empty, is ListSearchState.Idle -> {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.nothingIsHere),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.38f
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = selectedCard != null && !isLoading,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            selectedCard?.let { saveCard() }
                        },
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = MaterialTheme.dimens.strokeThick
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.apply),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Видео трека: выбранное сейчас, а если его нет, то, из которого трек скачан */
private fun Layer.CreateCardPage.videoLink(): LinkData? = ObjectData.Card.Music(
    image = ImageData.Url(""),
    song = song,
    sourceLink = sourceLink,
    horizontalVideo = horizontalVideo
).videoLink()

/** Делает обложкой кадр из видео: у файла первый, у YouTube превью ролика. */
@Composable
private fun CoverFromVideoButton(
    video: LinkData,
    modifier: Modifier = Modifier,
    onCover: (ImageData) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }

    Button(
        enabled = !isLoading,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            isLoading = true
            coroutineScope.launch {
                val cover = saveVideoFrame(context, video)
                isLoading = false
                if (cover != null) onCover(cover)
                else Toast.makeText(context, R.string.coverFromVideoFailed, Toast.LENGTH_LONG).show()
            }
        },
        modifier = modifier,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        contentPadding = PaddingValues(MaterialTheme.spacing.medium)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
        ) {
            Icon(
                imageVector = SmartDisplayIco,
                contentDescription = null,
                modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
            )
            Text(
                text = stringResource(R.string.coverFromVideo),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}
