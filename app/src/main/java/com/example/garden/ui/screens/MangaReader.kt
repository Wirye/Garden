package com.example.garden.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.garden.MangaDexClient
import com.example.garden.R
import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.ChapterVariant
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.StrokeText
import com.example.garden.ui.components.icons.CheckIco
import com.example.garden.ui.components.icons.EpisodesMenuOpenIco
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.components.icons.SettingsIco
import com.example.garden.ui.components.icons.SkipNextFilledIco
import com.example.garden.ui.components.icons.SkipPreviousFilledIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.clearFocus
import com.example.garden.utils.forStorage
import com.example.garden.utils.pickLanguage
import com.example.garden.viewmodel.MainViewModel
import com.github.wirye.mangaDexKt.model.ChapterPages
import com.github.wirye.mangaDexKt.model.ImageQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private const val PROGRESS_SAVE_DELAY_MS = 800L
private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private val PagePlaceholderHeight = 480.dp

// ───────────────────────────── модели состояния ─────────────────────────────

private enum class ReaderMode { Vertical, Pages }

/** Перевод главы: локальные страницы на языке X или перевод команды на MangaDex. */
private sealed interface Translation {
    val label: String
    val language: String
}

private data class LocalTranslation(override val language: String) : Translation {
    override val label: String get() = language.uppercase()
}

private data class WebTranslation(val variant: ChapterVariant) : Translation {
    override val language: String get() = variant.language
    override val label: String get() = "${variant.language.uppercase()} · ${variant.group}"
}

private sealed interface ChapterContent {
    data object Loading : ChapterContent
    data class Ready(val pages: List<Any>, val web: ChapterPages?) : ChapterContent
    data class Error(val message: String?) : ChapterContent
}

private fun ChapterInfo.translations(): List<Translation> =
    pages.flatMap { p -> p.variants.map { it.language } }.distinct().map { LocalTranslation(it) } +
            variants.map { WebTranslation(it) }

/** Тот же перевод → тот же язык → язык системы → первый доступный. */
private fun List<Translation>.pick(preferred: String?): Translation? {
    if (preferred != null) {
        firstOrNull { it.label == preferred }?.let { return it }
        val lang = preferred.substringBefore(" ·")
        firstOrNull { it.language.equals(lang, ignoreCase = true) }?.let { return it }
    }
    val systemLanguage = pickLanguage(map { it.language })
    return firstOrNull { it.language == systemLanguage } ?: firstOrNull()
}

private fun ImageData.toModel(): Any? = when (this) {
    is ImageData.Url -> url
    is ImageData.Device -> if (path.startsWith("/")) File(path) else path.toUri()
    is ImageData.Resource -> null
}

// ───────────────────────────── экран читалки ─────────────────────────────

/**
 * @param id id сохранённой карточки; null — web-карточка, прогресс живёт только в памяти.
 */
@Composable
fun MangaReaderScreen(
    chapters: List<ChapterInfo>,
    title: String,
    id: Long?,
    closeLayer: () -> Unit,
    mainViewModel: MainViewModel,
    startChapterPosition: Int? = null, // по умолчанию — где остановились
    lastTranslation: String? = null,   // последний выбранный перевод карточки
) {
    val context = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findReaderActivity() }

    // Не rememberSaveable: у локальной манги страниц может быть столько, что Bundle не вытянет.
    var chaptersList by remember { mutableStateOf(chapters.sortedBy { it.position }) }
    var currentPosition by rememberSaveable {
        mutableIntStateOf(
            startChapterPosition
                ?: chapters.continueTarget()?.first
                ?: chaptersList.firstOrNull()?.position
                ?: 0
        )
    }
    var translationLabel by rememberSaveable { mutableStateOf(lastTranslation) }
    var dataSaver by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf(ReaderMode.Vertical) }
    var rtl by rememberSaveable { mutableStateOf(false) }

    var content by remember { mutableStateOf<ChapterContent>(ChapterContent.Loading) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pendingPage by remember { mutableStateOf<Int?>(null) }
    var uiVisible by remember { mutableStateOf(true) }
    var sheetOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }

    val pages = (content as? ChapterContent.Ready)?.pages.orEmpty()
    val listState = rememberLazyListState()
    // +1 — финальная страница «глава прочитана»
    val pagerState = rememberPagerState { if (pages.isEmpty()) 0 else pages.size + 1 }

    val currentChapter = chaptersList.firstOrNull { it.position == currentPosition }
    val translations = remember(currentChapter?.pages, currentChapter?.variants) {
        currentChapter?.translations().orEmpty()
    }
    val translation = translations.pick(translationLabel)

    // ── вспомогательные функции ──
    fun persistProgress() {
        val size = (content as? ChapterContent.Ready)?.pages?.size ?: return
        if (size == 0) return
        val idx = chaptersList.indexOfFirst { it.position == currentPosition }
        if (idx < 0) return
        val old = chaptersList[idx]
        val page = currentPage.coerceIn(0, size - 1)
        val pr = ((page + 1).toFloat() / size).coerceIn(0f, 1f)
        val read = old.read || page >= size - 1
        if (old.positionPr == pr && old.read == read) return
        val newList = chaptersList.toMutableList().also { it[idx] = old.copy(positionPr = pr, read = read) }
        chaptersList = newList
        // viewModelScope внутри — сохранение переживёт закрытие экрана
        if (id != null) {
            Log.e("IDIDID", "$id  ${newList.forStorage()}")
            mainViewModel.updateMangaCardChaptersProgress(id, newList.forStorage())
        }
    }

    fun neighbor(delta: Int): ChapterInfo? {
        val idx = chaptersList.indexOfFirst { it.position == currentPosition }
        return if (idx < 0) null else chaptersList.getOrNull(idx + delta)
    }

    fun switchChapter(position: Int) {
        if (position == currentPosition) return
        persistProgress()
        pendingPage = null
        zoomed = false
        currentPosition = position
    }

    fun selectTranslation(t: Translation) {
        if (t.label == translation?.label) return
        persistProgress()
        pendingPage = currentPage // продолжаем с той же страницы
        translationLabel = t.label
        if (id != null) mainViewModel.updateMangaCardLastTranslation(id, t.label)
    }

    fun selectDataSaver(value: Boolean) {
        if (value == dataSaver) return
        pendingPage = currentPage
        dataSaver = value
    }

    fun goToPage(page: Int) {
        scope.launch {
            if (mode == ReaderMode.Vertical) listState.animateScrollToItem(page)
            else pagerState.animateScrollToPage(page)
        }
    }

    // ── экран не гаснет, системные панели скрыты ──
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(activity) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { persistProgress() }
    DisposableEffect(Unit) { onDispose { persistProgress() } }

    // ── загрузка страниц при смене главы / перевода / качества ──
    LaunchedEffect(currentPosition, translation, dataSaver, reloadToken) {
        content = ChapterContent.Loading
        val chapter = chaptersList.firstOrNull { it.position == currentPosition }
        val t = translation
        if (chapter == null || t == null) {
            content = ChapterContent.Ready(emptyList(), null)
            return@LaunchedEffect
        }

        val loaded: ChapterContent = when (t) {
            is LocalTranslation -> ChapterContent.Ready(
                pages = chapter.pages.sortedBy { it.position }.mapNotNull { page ->
                    // у переводов бывает разное число страниц: чужие в конец главы не добавляем
                    page.variants.firstOrNull { it.language == t.language }?.content?.toModel()
                },
                web = null
            )

            is WebTranslation -> when (val link = t.variant.link) {
                is LinkData.MangaDexChapter -> MangaDexClient.reader.getChapterPages(link.id).fold(
                    onSuccess = { cp ->
                        ChapterContent.Ready(
                            pages = cp.pageUrls(if (dataSaver) ImageQuality.DATA_SAVER else ImageQuality.DATA),
                            web = cp
                        )
                    },
                    onFailure = { ChapterContent.Error(it.message) }
                )

                else -> ChapterContent.Error(null)
            }
        }

        if (loaded is ChapterContent.Ready && pendingPage == null && loaded.pages.isNotEmpty()) {
            val size = loaded.pages.size
            pendingPage = if (!chapter.read && chapter.positionPr in 0.01f..0.99f)
                ((chapter.positionPr * size).roundToInt() - 1).coerceIn(0, size - 1)
            else 0
        }
        content = loaded
    }

    // ── прыжок на нужную страницу после загрузки / смены режима ──
    LaunchedEffect(content, mode) {
        val ready = content as? ChapterContent.Ready ?: return@LaunchedEffect
        if (ready.pages.isEmpty()) return@LaunchedEffect
        val target = (pendingPage ?: currentPage).coerceIn(0, ready.pages.size - 1)
        currentPage = target
        try {
            // pendingPage держим до конца прокрутки, чтобы трекер страниц не перезаписал currentPage
            if (mode == ReaderMode.Vertical) listState.scrollToItem(target)
            else pagerState.scrollToPage(target)
        } finally {
            pendingPage = null
        }
    }

    // ── текущая страница ──
    LaunchedEffect(mode) {
        if (mode == ReaderMode.Vertical) {
            snapshotFlow {
                val size = (content as? ChapterContent.Ready)?.pages?.size ?: 0
                when {
                    size == 0 -> 0
                    !listState.canScrollForward -> size - 1 // долистали до конца
                    else -> listState.firstVisibleItemIndex.coerceAtMost(size - 1)
                }
            }.collect { if (pendingPage == null) currentPage = it }
        } else {
            snapshotFlow {
                val size = (content as? ChapterContent.Ready)?.pages?.size ?: 0
                if (size == 0) 0 else pagerState.currentPage.coerceAtMost(size - 1)
            }.collect { if (pendingPage == null) currentPage = it }
        }
    }

    // ── сохранение прогресса с задержкой ──
    LaunchedEffect(currentPage, content) {
        if (content !is ChapterContent.Ready) return@LaunchedEffect
        delay(PROGRESS_SAVE_DELAY_MS.milliseconds)
        persistProgress()
    }

    BackHandler(enabled = sheetOpen) { sheetOpen = false }

    // ссылки MangaDex@Home живут ~15 минут — при ошибке перезапрашиваем
    val onPageError: () -> Unit = {
        val web = (content as? ChapterContent.Ready)?.web
        if (web != null && web.isLikelyExpired) {
            pendingPage = currentPage
            reloadToken++
        }
    }

    val prevChapter = neighbor(-1)
    val nextChapter = neighbor(1)
    val buttonColors = IconButtonDefaults.iconButtonColors(
        containerColor = Color.Transparent,
        contentColor = Color.White,
        disabledContainerColor = Color.Transparent,
        disabledContentColor = Color.White.copy(alpha = 0.38f),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .blockGestures()
            .clearFocus(focusManager)
    ) {
        // ── страницы ──
        when (val c = content) {
            ChapterContent.Loading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White
            )

            is ChapterContent.Error -> Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = MaterialTheme.spacing.large),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
            ) {
                Text(
                    text = c.message ?: stringResource(R.string.playerUnknownError),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Button(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    pendingPage = currentPage
                    reloadToken++
                }) { Text(stringResource(R.string.playerRetry)) }
            }

            is ChapterContent.Ready -> if (c.pages.isEmpty()) {
                Text(
                    text = stringResource(R.string.readerNoPages),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = MaterialTheme.spacing.large)
                        .clickable { uiVisible = !uiVisible }
                )
            } else if (mode == ReaderMode.Vertical) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = {
                                uiVisible = !uiVisible
                            })
                        }
                ) {
                    itemsIndexed(c.pages, key = { index, _ -> "$currentPosition-$index" }) { _, model ->
                        ReaderPageImage(
                            model = model,
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.FillWidth,
                            placeholderHeight = PagePlaceholderHeight,
                            onError = onPageError
                        )
                    }
                    item(key = "end-$currentPosition") {
                        ChapterEnd(
                            next = nextChapter,
                            onNext = { nextChapter?.let { switchChapter(it.position) } },
                            onClose = closeLayer
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = rtl,
                    userScrollEnabled = !zoomed,
                    beyondViewportPageCount = 1, // соседние страницы подгружаются заранее
                    key = { "$currentPosition-$it" },
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    if (page >= c.pages.size) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures(onTap = {
                                        uiVisible = !uiVisible
                                    })
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            ChapterEnd(
                                next = nextChapter,
                                onNext = { nextChapter?.let { switchChapter(it.position) } },
                                onClose = closeLayer
                            )
                        }
                    } else {
                        ZoomablePage(
                            model = c.pages[page],
                            isCurrent = pagerState.currentPage == page,
                            onZoomChange = { zoomed = it },
                            onTap = { fraction ->
                                // края экрана листают, центр — показывает/прячет интерфейс
                                val forward = if (rtl) fraction < 0.3f else fraction > 0.7f
                                val backward = if (rtl) fraction > 0.7f else fraction < 0.3f
                                when {
                                    forward -> goToPage((pagerState.currentPage + 1).coerceAtMost(c.pages.size))
                                    backward -> goToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                    else -> uiVisible = !uiVisible
                                }
                            },
                            onError = onPageError
                        )
                    }
                }
            }
        }

        // ── верхняя панель ──
        AnimatedVisibility(
            visible = uiVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.7f),
                                Color.Transparent
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CloseButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        focusManager.clearFocus()
                        persistProgress()
                        closeLayer()
                    }
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium
                    )
                    // перевод + команда (MangaDex требует указывать авторов перевода)
                    translation?.let {
                        Text(
                            text = it.label,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        // ── нижняя панель ──
        AnimatedVisibility(
            visible = uiVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.7f)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(MaterialTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(Modifier.weight(1f, fill = false)) {
                        currentChapter?.let { StrokeText(text = chapterTitle(it), maxLines = 1) }
                        currentChapter?.name?.takeIf { it.isNotBlank() }?.let { StrokeText(text = it, maxLines = 1) }
                    }
                    if (pages.isNotEmpty()) {
                        StrokeText(text = "${currentPage + 1}/${pages.size}", maxLines = 1)
                    }
                }

                if (pages.size > 1) {
                    PageSlider(
                        page = currentPage,
                        pageCount = pages.size,
                        reversed = mode == ReaderMode.Pages && rtl,
                        onPageSelected = { goToPage(it) }
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // слева: все главы
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        IconButton(onClick = { sheetOpen = true }, colors = buttonColors) {
                            Icon(
                                modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                                imageVector = EpisodesMenuOpenIco,
                                contentDescription = stringResource(R.string.readerChaptersList)
                            )
                        }
                    }

                    // центр: предыдущая / следующая глава
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.large),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { prevChapter?.let { switchChapter(it.position) } },
                            enabled = prevChapter != null,
                            colors = buttonColors
                        ) {
                            Icon(
                                SkipPreviousFilledIco,
                                stringResource(R.string.readerPrevChapter),
                                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                            )
                        }
                        IconButton(
                            onClick = { nextChapter?.let { switchChapter(it.position) } },
                            enabled = nextChapter != null,
                            colors = buttonColors
                        ) {
                            Icon(
                                SkipNextFilledIco,
                                stringResource(R.string.readerNextChapter),
                                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                            )
                        }
                    }

                    // справа: настройки
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        Box {
                            IconButton(onClick = { menuOpen = true }, colors = buttonColors) {
                                Icon(
                                    SettingsIco,
                                    stringResource(R.string.readerSettings),
                                    modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                                )
                            }
                            ReaderSettingsMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                mode = mode,
                                onMode = {
                                    if (it != mode) {
                                        pendingPage = currentPage
                                        zoomed = false
                                        mode = it
                                    }
                                },
                                rtl = rtl,
                                onRtl = { rtl = it },
                                showQuality = translation is WebTranslation,
                                dataSaver = dataSaver,
                                onDataSaver = ::selectDataSaver,
                                translations = translations,
                                selected = translation,
                                onTranslation = ::selectTranslation
                            )
                        }
                    }
                }
            }
        }

        // ── боковая шторка со списком глав ──
        ChaptersSideSheet(
            visible = sheetOpen,
            chapters = chaptersList,
            currentPosition = currentPosition,
            onSelect = { position ->
                focusManager.clearFocus()
                sheetOpen = false
                switchChapter(position)
            },
            onDismiss = {
                focusManager.clearFocus()
                sheetOpen = false
            }
        )
    }
}

// ───────────────────────────── UI-компоненты ─────────────────────────────

/** Одна страница: картинка + лоадер + повтор при ошибке. */
@Composable
private fun ReaderPageImage(
    model: Any,
    modifier: Modifier,
    contentScale: ContentScale,
    placeholderHeight: Dp?,
    onError: () -> Unit,
) {
    val context = LocalContext.current
    var attempt by remember(model) { mutableIntStateOf(0) }
    val request = remember(model, attempt) {
        ImageRequest.Builder(context)
            .data(model)
            .setParameter("attempt", attempt)
            .crossfade(true)
            .build()
    }
    val placeholder = if (placeholderHeight != null) Modifier.height(placeholderHeight) else Modifier.fillMaxHeight()

    SubcomposeAsyncImage(
        model = request,
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier,
        loading = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(placeholder),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = Color.White) }
        },
        error = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(placeholder),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium, Alignment.CenterVertically)
            ) {
                Text(stringResource(R.string.readerPageLoadError), color = Color.White)
                Button(onClick = { attempt++ }) { Text(stringResource(R.string.playerRetry)) }
            }
        },
        onError = { onError() }
    )
}

/** Страница для постраничного режима: щипок / двойной тап — зум, тап — колбэк с долей ширины. */
@Composable
private fun ZoomablePage(
    model: Any,
    isCurrent: Boolean,
    onZoomChange: (Boolean) -> Unit,
    onTap: (Float) -> Unit,
    onError: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val currentOnTap by rememberUpdatedState(onTap)

    fun clamp(value: Offset, s: Float): Offset {
        val maxX = boxSize.width * (s - 1f) / 2f
        val maxY = boxSize.height * (s - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM)
        offset = if (newScale == 1f) Offset.Zero else clamp(offset + panChange, newScale)
        scale = newScale
    }

    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(scale > 1f, isCurrent) { if (isCurrent) onZoomChange(scale > 1f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { currentOnTap(it.x / size.width) },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            scale = DOUBLE_TAP_ZOOM
                            offset = clamp((center - tap) * (DOUBLE_TAP_ZOOM - 1f), DOUBLE_TAP_ZOOM)
                        }
                    }
                )
            }
            // без зума одиночный палец не перехватываем — листает пейджер
            .transformable(transformState, canPan = { scale > 1f })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        contentAlignment = Alignment.Center
    ) {
        ReaderPageImage(
            model = model,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            placeholderHeight = null,
            onError = onError
        )
    }
}

@Composable
private fun PageSlider(
    page: Int,
    pageCount: Int,
    reversed: Boolean,
    onPageSelected: (Int) -> Unit,
) {
    val last = (pageCount - 1).coerceAtLeast(1)
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shown = dragValue ?: page.toFloat()
    Slider(
        value = if (reversed) last - shown else shown,
        onValueChange = { v -> dragValue = if (reversed) last - v else v },
        onValueChangeFinished = {
            dragValue?.let { onPageSelected(it.roundToInt().coerceIn(0, pageCount - 1)) }
            dragValue = null
        },
        valueRange = 0f..last.toFloat(),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ChapterEnd(
    next: ChapterInfo?,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp, horizontal = MaterialTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
    ) {
        Text(
            text = stringResource(R.string.readerChapterEnd),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium
        )
        if (next != null) {
            Button(onClick = onNext) {
                Text(stringResource(R.string.readerToNextChapter) + ": " + chapterTitle(next))
            }
        } else {
            Text(
                text = stringResource(R.string.readerLastChapter),
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
            Button(onClick = onClose) { Text(stringResource(R.string.readerClose)) }
        }
    }
}

@Composable
private fun ReaderSettingsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    mode: ReaderMode,
    onMode: (ReaderMode) -> Unit,
    rtl: Boolean,
    onRtl: (Boolean) -> Unit,
    showQuality: Boolean,
    dataSaver: Boolean,
    onDataSaver: (Boolean) -> Unit,
    translations: List<Translation>,
    selected: Translation?,
    onTranslation: (Translation) -> Unit,
) {
    val check: @Composable (Boolean) -> Unit = { on ->
        if (on) Icon(CheckIco, null, modifier = Modifier.size(MaterialTheme.dimens.iconMedium))
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        ReaderMenuHeader(stringResource(R.string.readerMode))
        DropdownMenuItem(
            text = { Text(stringResource(R.string.readerModeVertical)) },
            trailingIcon = { check(mode == ReaderMode.Vertical) },
            onClick = { onMode(ReaderMode.Vertical) }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.readerModePages)) },
            trailingIcon = { check(mode == ReaderMode.Pages) },
            onClick = { onMode(ReaderMode.Pages) }
        )
        if (mode == ReaderMode.Pages) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.readerRtl)) },
                trailingIcon = { Switch(checked = rtl, onCheckedChange = null) },
                onClick = { onRtl(!rtl) }
            )
        }

        if (showQuality) {
            HorizontalDivider()
            ReaderMenuHeader(stringResource(R.string.readerQuality))
            DropdownMenuItem(
                text = { Text(stringResource(R.string.readerQualityOriginal)) },
                trailingIcon = { check(!dataSaver) },
                onClick = { onDataSaver(false) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.readerQualitySaver)) },
                trailingIcon = { check(dataSaver) },
                onClick = { onDataSaver(true) }
            )
        }

        if (translations.size > 1) {
            HorizontalDivider()
            ReaderMenuHeader(stringResource(R.string.readerTranslation))
            translations.forEach { t ->
                DropdownMenuItem(
                    text = { Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = { check(t.label == selected?.label) },
                    onClick = { onTranslation(t) }
                )
            }
        }
    }
}

@Composable
private fun ReaderMenuHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun ChaptersSideSheet(
    visible: Boolean,
    chapters: List<ChapterInfo>,
    currentPosition: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val reversed = remember(chapters) { chapters.asReversed() } // новые сверху
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val filtered = remember(reversed, query) {
        val q = query.trim()
        if (q.isEmpty()) reversed
        else reversed.filter { (it.number ?: it.position.toString()).contains(q) }
    }

    LaunchedEffect(visible) {
        if (visible) {
            val idx = filtered.indexOfFirst { it.position == currentPosition }
            if (idx >= 0) listState.scrollToItem(idx)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.8f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(MaterialTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.filter { c -> c.isDigit() || c == '.' } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = {
                        Icon(SearchIco, null, modifier = Modifier.size(MaterialTheme.dimens.iconMedium))
                    },
                    placeholder = { Text(stringResource(R.string.searchByChapterNumber), maxLines = 1) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = CircleShape
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.nothingIsHere),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
                ) {
                    items(filtered, key = { it.position }) { chapter ->
                        val shape = MaterialTheme.shapes.medium
                        Box(
                            modifier = Modifier
                                .clip(shape)
                                .then(
                                    if (chapter.position == currentPosition)
                                        Modifier.border(
                                            2.dp,
                                            MaterialTheme.colorScheme.primary,
                                            shape
                                        )
                                    else Modifier
                                )
                                .clickable { onSelect(chapter.position) }
                        ) { ChapterPreview(chapter) }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── утилиты ─────────────────────────────

private tailrec fun Context.findReaderActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findReaderActivity()
    else -> null
}
