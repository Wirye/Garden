package com.example.garden.ui.screens.musicplayer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp as lerpRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.MusicDisplayMode
import com.example.garden.musicplayer.artistNames
import com.example.garden.ui.components.CardExtraAction
import com.example.garden.ui.components.icons.DeleteIco
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.theme.windowSizeClass
import com.example.garden.ui.utils.RequestNotificationPermissionOnce
import com.example.garden.viewmodel.LayersViewModel
import com.example.garden.viewmodel.MusicPlayerViewModel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow


enum class PlayerLayoutMode { Portrait, TwoPane, Fullscreen }

data class PlayerLayoutInfo(
    val mode: PlayerLayoutMode,
    val queueAvailable: Boolean,
)

@Composable
fun currentPlayerLayoutInfo(): PlayerLayoutInfo {
    val sizeClass = MaterialTheme.windowSizeClass
    val widthCompact = sizeClass.widthSizeClass == WindowWidthSizeClass.Compact
    val heightCompact = sizeClass.heightSizeClass == WindowHeightSizeClass.Compact

    val mode = when {
        widthCompact && heightCompact -> PlayerLayoutMode.Fullscreen
        !widthCompact -> PlayerLayoutMode.TwoPane
        else -> PlayerLayoutMode.Portrait
    }
    return PlayerLayoutInfo(mode = mode, queueAvailable = !heightCompact)
}

private val MiniHeight = 64.dp
private val CapsuleWidth = 140.dp
private val CapsuleHeight = 80.dp
private val CapsuleMargin = 16.dp
private val ArtCornerExpanded = 24.dp
private val ArtCornerFolded = 10.dp
private val CapsuleBlur = 14.dp
private val LyricsBannerBlur = 24.dp

private const val FLING_VELOCITY_PX_S = 900f
private const val SWIPE_FLING_PX_S = 800f
private const val SHEET_FLING_PX_S = 1200f
private const val COLLAPSED_FADE_SPEED = 4f // свёрнутый вид исчезает за первые 25% раскрытия
private const val SEEK_STEP_MS = 10_000L
private const val FULLSCREEN_HIDE_DELAY_MS = 5_000L

private val MorphSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)
private val PanelSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium
)

/**
 * Сколько пикселей пальцу пройти от развёрнутого вида до свёрнутого. Берём больший из путей краёв карточки:
 * у капсулы вверху экрана верхний край почти не двигается, зато нижний проходит весь экран.
 */
private fun collapseRange(collapsed: Rect, screenHeight: Float): Float =
    max(collapsed.top, screenHeight - collapsed.bottom).coerceAtLeast(1f)

/**
 * Единственная точка входа плеера: рисуется поверх всех слоёв.
 *
 * @param bottomBarVisible будет ли виден bottom nav, когда плеер свёрнут (мини) или нет (капсула)
 * @param bottomBarHeight высота bottom nav вместе с системным отступом
 * @param onOpenArtist получает СЫРУЮ строку автора (с %MB$id%MB$, если есть); логика открытия твоя
 * @param getTrackActions пункты меню «ещё»
 * @param progress 0 = свёрнут (мини/капсула), 1 = развёрнут: вместе с ним уезжает bottom nav
 * @param onToggleFavourite запись в БД твоя; на экране значок переключается сразу
 */
@Composable
fun MusicPlayer(
    layersViewModel: LayersViewModel,
    bottomBarVisible: Boolean,
    bottomBarHeight: Dp,
    onOpenArtist: (rawArtist: String) -> Unit,
    modifier: Modifier = Modifier,
    onToggleFavourite: (ObjectData.Card.Music) -> Unit = {},
    getTrackActions: (ObjectData.Card.Music) -> List<CardExtraAction> = { emptyList() },
    progress: MorphProgress = remember { MorphProgress(0f) },
    musicPlayerViewModel: MusicPlayerViewModel = viewModel(),
) {
    val layer = layersViewModel.musicPlayerLayer ?: return

    val state by musicPlayerViewModel.state.collectAsStateWithLifecycle()
    val videoPlayer by musicPlayerViewModel.videoPlayer.collectAsStateWithLifecycle()
    // карточка приходит из очереди и обновляется вместе с БД
    val track = state.track ?: layer.card
    val expanded = layersViewModel.isMusicPlayerExpanded
    val layoutInfo = currentPlayerLayoutInfo()
    val mode = layoutInfo.mode
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val cover = state.cover ?: track.image
    val colors = rememberPlayerColors(cover)
    val queue = musicPlayerViewModel.queue

    val topContent = layersViewModel.backStack.lastOrNull { it !is Layer.MusicPlayer }
    val hidden = topContent is Layer.VideoPlayer || topContent is Layer.MangaReader

    // ── панели «Далее» / «Текст» ──
    // panel - что запрошено; shownPanel - что рисуем (остаётся до конца анимации закрытия)
    var panel by rememberSaveable { mutableStateOf<PlayerPanel?>(null) }
    var shownPanel by remember { mutableStateOf(panel) }
    val panelProgress = remember { MorphProgress(if (panel != null) 1f else 0f) }
    val panelVisible by remember { derivedStateOf { panelProgress.value > 0.001f } }

    fun openPanel(target: PlayerPanel, velocity: Float = 0f) {
        panel = target
        shownPanel = target
        panelProgress.animateTo(scope, 1f, PanelSpring, initialVelocity = velocity)
    }

    fun closePanel(velocity: Float = 0f) {
        panel = null
        panelProgress.animateTo(scope, 0f, PanelSpring, initialVelocity = velocity)
    }

    fun togglePanel(target: PlayerPanel) {
        if (panel == target) closePanel() else openPanel(target)
    }

    val lyricsOverlayMode = mode != PlayerLayoutMode.Portrait // текст поверх баннера, а не шторка
    val lyricsOverlayWanted = panel == PlayerPanel.Lyrics && lyricsOverlayMode
    val lyricsOverlayShown = lyricsOverlayMode && shownPanel == PlayerPanel.Lyrics && panelVisible

    LaunchedEffect(expanded) { if (!expanded && panel != null) closePanel() }
    LaunchedEffect(layoutInfo.queueAvailable) {
        if (!layoutInfo.queueAvailable && panel == PlayerPanel.Queue) closePanel()
    }

    // Видео нужно, только пока экран включён и плеер виден; под текстом вместо него размытая картинка.
    var uiStarted by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { uiStarted = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { uiStarted = false }
    val videoVisible = state.displayMode == MusicDisplayMode.Video &&
            !hidden && uiStarted && (expanded || bottomBarVisible) && !lyricsOverlayShown
    LaunchedEffect(videoVisible) { musicPlayerViewModel.setVideoVisible(videoVisible) }
    DisposableEffect(Unit) { onDispose { musicPlayerViewModel.setVideoVisible(false) } }

    // восстановленная после перезапуска очередь ещё не играет, спрашивать рано
    if (state.isPlaying) RequestNotificationPermissionOnce()

    // стартует с 0, поэтому открытие всегда анимируется
    DisposableEffect(progress) { onDispose { progress.snapTo(0f) } }
    LaunchedEffect(expanded) { progress.animateTo(scope, if (expanded) 1f else 0f, MorphSpring) }

    // 0 = мини над bottom nav, 1 = капсула
    val formBlend by animateFloatAsState(
        targetValue = if (bottomBarVisible) 0f else 1f,
        animationSpec = tween(250),
        label = "collapsedForm"
    )

    // Зум - настройка плеера (хранится вечно), общая для Portrait и 2 panel.
    // Текст в 2 panel зумит баннер ВРЕМЕННО: значение в настройки не пишется, после закрытия зум возвращается.
    val persistedZoom = musicPlayerViewModel.artworkZoomed
    val zoomTarget = when (mode) {
        PlayerLayoutMode.Portrait -> persistedZoom
        PlayerLayoutMode.TwoPane -> persistedZoom || lyricsOverlayWanted
        PlayerLayoutMode.Fullscreen -> false
    }
    val zoom = remember { Animatable(if (zoomTarget) 1f else 0f) }
    LaunchedEffect(zoomTarget) { zoom.animateTo(if (zoomTarget) 1f else 0f, MorphSpring) }

    // Fullscreen: управление показывается тапом и прячется само через 5 с (пока открыт текст - не прячется)
    var fullscreenControls by rememberSaveable { mutableStateOf(true) }
    var fullscreenInteraction by remember { mutableIntStateOf(0) }
    LaunchedEffect(expanded) { if (expanded) fullscreenControls = true }
    LaunchedEffect(fullscreenControls, state.isPlaying, fullscreenInteraction, expanded, mode, panel) {
        if (expanded && mode == PlayerLayoutMode.Fullscreen && fullscreenControls &&
            state.isPlaying && panel != PlayerPanel.Lyrics
        ) {
            delay(FULLSCREEN_HIDE_DELAY_MS.milliseconds)
            fullscreenControls = false
        }
    }

    // Значок избранного переключается сразу, а карточка обновится, когда изменение дойдёт до БД.
    var favouriteOverride by remember(track.id, track.favourite) { mutableStateOf<Boolean?>(null) }
    val favourite = favouriteOverride ?: track.favourite

    // «Назад»: сначала закрывает панель, потом сворачивает плеер (обработчик, объявленный позже, главнее)
    BackHandler(enabled = expanded) { layersViewModel.collapseMusicPlayer() }
    BackHandler(enabled = panel != null) { closePanel() }

    if (hidden) return

    val dismiss = remember { MorphProgress(0f, Float.POSITIVE_INFINITY) } // смах мини вниз, px
    val swipeX = remember { MorphProgress(0f, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY) } // свайп мини, px
    val capsuleDrag = remember { CapsuleDragState() }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(capsuleDrag.overTrash) {
        if (capsuleDrag.overTrash) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    // Закрыть плеер полностью: остановить музыку, убрать уведомление и слой.
    val closePlayer = {
        musicPlayerViewModel.close()
        layersViewModel.closeMusicPlayer()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val width = maxWidth
        val height = maxHeight
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val miniHeightPx = with(density) { MiniHeight.toPx() }
        val capsuleWidthPx = with(density) { CapsuleWidth.toPx() }
        val capsuleHeightPx = with(density) { CapsuleHeight.toPx() }
        val capsuleMarginPx = with(density) { CapsuleMargin.toPx() }
        val capsuleBlurPx = with(density) { CapsuleBlur.toPx() }
        val lyricsBlurPx = with(density) { LyricsBannerBlur.toPx() }
        val foldedCornerPx = with(density) { ArtCornerFolded.toPx() }
        val barPx = with(density) { bottomBarHeight.toPx() }

        // Отступы со всех сторон: системные панели + вырез камеры (в ландшафте важны левый и правый).
        val insetSource = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val layoutDirection = LocalLayoutDirection.current
        val insets = PlayerInsets(
            left = insetSource.getLeft(density, layoutDirection).toFloat(),
            top = insetSource.getTop(density).toFloat(),
            right = insetSource.getRight(density, layoutDirection).toFloat(),
            bottom = insetSource.getBottom(density).toFloat(),
        )
        val insetLeftDp = with(density) { insets.left.toDp() }
        val insetRightDp = with(density) { insets.right.toDp() }
        val insetBottomDp = with(density) { insets.bottom.toDp() }

        val fullRect = Rect(0f, 0f, widthPx, heightPx)
        val portrait = remember(density, widthPx, heightPx, insets, layoutInfo.queueAvailable) {
            computePortraitMetrics(density, widthPx, heightPx, insets, layoutInfo.queueAvailable)
        }
        val twoPane = remember(density, widthPx, heightPx, insets) {
            computeTwoPaneMetrics(density, widthPx, heightPx, insets)
        }
        val panelMetrics = remember(density, widthPx, heightPx, insets) {
            computePortraitPanelMetrics(density, widthPx, heightPx, insets)
        }
        val twoPaneSheetRect = remember(density, widthPx, heightPx, insets, twoPane) {
            computeTwoPaneSheetRect(density, widthPx, heightPx, insets, twoPane)
        }
        val fullscreenLyricsRect = remember(density, widthPx, heightPx, insets) {
            computeFullscreenLyricsRect(density, widthPx, heightPx, insets)
        }

        // Складывание плеера в шапку при открытой шторке (только Portrait)
        val foldProgress: () -> Float = { if (mode == PlayerLayoutMode.Portrait) panelProgress.value else 0f }
        val lyricsOverlayProgress: () -> Float = {
            if (lyricsOverlayMode && shownPanel == PlayerPanel.Lyrics) panelProgress.value else 0f
        }

        val expandedArtRect: () -> Rect = {
            when (mode) {
                PlayerLayoutMode.Portrait -> lerpRect(portrait.artRect, panelMetrics.foldedArtRect, panelProgress.value)
                PlayerLayoutMode.TwoPane -> twoPane.artRect
                PlayerLayoutMode.Fullscreen -> fullRect
            }
        }
        val artCornerExpandedPx =
            if (mode == PlayerLayoutMode.Fullscreen) 0f else with(density) { ArtCornerExpanded.toPx() }

        val miniRect = Rect(0f, heightPx - barPx - miniHeightPx, widthPx, heightPx - barPx)
        val miniArtRect = Rect(0f, miniRect.top, miniHeightPx, miniRect.bottom)

        // Капсулу можно двигать куда угодно (dragBounds); после отпускания она прилипает к ближайшему углу.
        val dragBounds = Rect(
            0f, 0f,
            (widthPx - capsuleWidthPx).coerceAtLeast(0f),
            (heightPx - capsuleHeightPx).coerceAtLeast(0f)
        )
        val settleLeft = insets.left + capsuleMarginPx
        val settleTop = insets.top + capsuleMarginPx
        val settleRight = (widthPx - insets.right - capsuleWidthPx - capsuleMarginPx).coerceAtLeast(settleLeft)
        val settleBottom = (heightPx - insets.bottom - capsuleHeightPx - capsuleMarginPx).coerceAtLeast(settleTop)
        val settleBounds = Rect(settleLeft, settleTop, settleRight, settleBottom)
        val capsuleSize = Size(capsuleWidthPx, capsuleHeightPx)
        val capsuleRect: () -> Rect = {
            val o = capsuleDrag.offset
            val topLeft = if (o != null) {
                Offset(o.x.coerceIn(0f, dragBounds.right), o.y.coerceIn(0f, dragBounds.bottom))
            } else {
                capsuleDrag.anchor.topLeft(settleBounds)
            }
            Rect(topLeft, capsuleSize)
        }
        // Корзина: внизу по центру, чуть выше края
        val trashCenter = Offset(widthPx / 2f, heightPx - insets.bottom - with(density) { 56.dp.toPx() })
        val trashRadiusPx = with(density) { 84.dp.toPx() }
        val capsuleHalf = Offset(capsuleWidthPx / 2f, capsuleHeightPx / 2f)
        val screenSize = Size(widthPx, heightPx)
        val velocityTracker = remember { VelocityTracker() }

        // Всё ниже - лямбды: состояния читаются в фазах layout/draw, а не в композиции.
        val collapsedRect: () -> Rect = { lerpRect(miniRect, capsuleRect(), formBlend) }
        val currentRect: () -> Rect = { lerpRect(collapsedRect(), fullRect, progress.value) }
        val cornerPx: () -> Float = {
            lerp(lerp(0f, capsuleHeightPx / 2f, formBlend), 0f, progress.value)
        }

        // Общая обложка: мини-квадрат слева → капсула целиком → место в раскладке.
        val baseArtRect: () -> Rect = {
            lerpRect(lerpRect(miniArtRect, capsuleRect(), formBlend), expandedArtRect(), progress.value)
        }
        // Зум живёт только пока плеер раскрыт и не сложен в шапку.
        val zoomEffective: () -> Float = { zoom.value * progress.value * (1f - foldProgress()) }

        val collapsedWBBCorner = with(density) { MaterialTheme.spacing.small.toPx() }
        val artCornerPx: () -> Float = {
            val collapsed = lerp(collapsedWBBCorner, capsuleHeightPx / 2f, formBlend)
            val expandedCorner = lerp(artCornerExpandedPx, foldedCornerPx, foldProgress())
            lerp(lerp(collapsed, expandedCorner, progress.value), 0f, zoomEffective())
        }
        val artBlurPx: () -> Float = {
            lerp(0f, capsuleBlurPx, formBlend * (1f - progress.value)) + lyricsOverlayProgress() * lyricsBlurPx
        }

        val padding = with(density) { MaterialTheme.spacing.small.toPx() }
        val bannerPadding: () -> Float = {
            lerp(lerp(padding, 0f, formBlend), 0f, progress.value)
        }

        // Формулы зума по режимам (каждая правится в PlayerGeometry.kt)
        val portraitZoomSpec: (Rect, Float?) -> ArtworkZoom = { base, aspect ->
            artworkZoomFor(base, widthPx, aspect).withBottomLimit(portrait.headerBottomPx)
        }
        val twoPaneZoomSpec: (Rect, Float?) -> ArtworkZoom = { base, aspect ->
            twoPaneArtworkZoomFor(base, twoPane.zoomFrame, aspect)
        }
        val noZoomSpec: (Rect, Float?) -> ArtworkZoom = { base, _ -> ArtworkZoom(base, 1f) }
        val zoomSpec = when (mode) {
            PlayerLayoutMode.Portrait -> portraitZoomSpec
            PlayerLayoutMode.TwoPane -> twoPaneZoomSpec
            PlayerLayoutMode.Fullscreen -> noZoomSpec
        }

        val collapsedColor = MaterialTheme.colorScheme.surfaceContainer

        // Шторка: Portrait - от низа шапки до низа экрана; 2 panel - правая половина ниже верхней панели
        val sheetRect = if (mode == PlayerLayoutMode.Portrait) panelMetrics.sheetRect else twoPaneSheetRect

        // ── перетаскивание: мини ↔ развёрнутый ──
        val latestCollapsedRect by rememberUpdatedState(collapsedRect)
        val overTrashScale = animateFloatAsState(
            targetValue = if (capsuleDrag.overTrash) 0.88f else 1f,
            animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
            label = "overTrashScale"
        )
        val miniDismissEnabled = !expanded && bottomBarVisible
        val capsuleDragEnabled = !expanded && !bottomBarVisible

        val queueSwipeEnabled = expanded && mode == PlayerLayoutMode.Portrait &&
                layoutInfo.queueAvailable && panel == null
        var queueDrag by remember { mutableStateOf(false) }

        val dragState = rememberDraggableState { delta ->
            val range = collapseRange(latestCollapsedRect(), heightPx)
            val sheetH = sheetRect.height.coerceAtLeast(1f)
            when {
                // тянем шторку; если вернули в ноль и тянут дальше вниз - переходим к сворачиванию плеера
                queueSwipeEnabled && queueDrag && !(panelProgress.value <= 0f && delta > 0f) ->
                    panelProgress.snapTo(panelProgress.value - delta / sheetH)

                // начало: плеер раскрыт полностью и палец идёт вверх
                queueSwipeEnabled && progress.value >= 1f && panelProgress.value <= 0f && delta < 0f -> {
                    queueDrag = true
                    shownPanel = PlayerPanel.Queue
                    panelProgress.snapTo(-delta / sheetH)
                }

                else -> {
                    queueDrag = false
                    if (miniDismissEnabled && progress.value <= 0f && (delta > 0f || dismiss.value > 0f)) {
                        // мини тянут вниз: уезжает на закрытие; перетянули обратно выше нуля - дальше раскрытие
                        val next = dismiss.value + delta
                        dismiss.snapTo(next)
                        if (next < 0f) progress.snapTo(-next / range)
                    } else {
                        progress.snapTo(progress.value - delta / range)
                    }
                }
            }
        }

        // при открытой панели жест «свернуть» отключён: шторка тянется сама
        val dragEnabled = if (expanded) mode == PlayerLayoutMode.Portrait && panel == null else bottomBarVisible
        val horizontalState = rememberDraggableState { delta ->
            if (progress.value <= 0f && dismiss.value <= 0f) swipeX.snapTo(swipeX.value + delta)
        }

        val sheetApplicable = mode != PlayerLayoutMode.Fullscreen && panelVisible && when (shownPanel) {
            PlayerPanel.Queue -> true
            PlayerPanel.Lyrics -> mode == PlayerLayoutMode.Portrait
            null -> false
        }
        // Шторку тянут вниз за шапку: прогресс панели следует за пальцем
        val sheetDragDelta: (Float) -> Unit = { d ->
            panelProgress.snapTo(panelProgress.value - d / sheetRect.height.coerceAtLeast(1f))
        }
        val sheetDragStopped: (Float) -> Unit = { v ->
            val close = v > SHEET_FLING_PX_S || (v > -SHEET_FLING_PX_S && panelProgress.value < 0.7f)
            val progressVelocity = -v / sheetRect.height.coerceAtLeast(1f)
            if (close) closePanel(progressVelocity)
            else panelProgress.animateTo(scope, 1f, PanelSpring, initialVelocity = progressVelocity)
        }

        val actions = PlayerActions(
            onCollapse = layersViewModel::collapseMusicPlayer,
            onSelectMode = musicPlayerViewModel::setDisplayMode,
            onTogglePlay = musicPlayerViewModel::togglePlay,
            onPrevious = musicPlayerViewModel::skipPrevious,
            onNext = musicPlayerViewModel::skipNext,
            onToggleRepeat = musicPlayerViewModel::toggleRepeat,
            onSeek = musicPlayerViewModel::seekTo,
            onToggleFavourite = {
                favouriteOverride = !favourite
                onToggleFavourite(track)
            },
            onOpenLyrics = { togglePanel(PlayerPanel.Lyrics) },
            onOpenQueue = { if (layoutInfo.queueAvailable) togglePanel(PlayerPanel.Queue) },
            onOpenArtist = onOpenArtist,
            lyricsOpen = panel == PlayerPanel.Lyrics,
            menu = getTrackActions(track),
        )

        // Корзина лежит под карточкой, чтобы капсула рисовалась поверх неё
        TrashTarget(
            visible = capsuleDrag.dragging && !expanded,
            active = capsuleDrag.overTrash,
            center = trashCenter
        )

        Box(
            modifier = Modifier
                .offset {
                    val r = currentRect()
                    IntOffset(
                        (r.left + swipeX.value).roundToInt(),
                        (r.top + dismiss.value).roundToInt()
                    )
                }
                .layout { measurable, _ ->
                    val r = currentRect()
                    val w = r.width.roundToInt().coerceAtLeast(0)
                    val h = r.height.roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    shape = RoundedCornerShape(cornerPx())
                    clip = true
                    val absorbed = capsuleDrag.absorb.value
                    val s = (1f - absorbed) * overTrashScale.value
                    scaleX = s
                    scaleY = s
                    val dismissFade = (1f - dismiss.value / (miniHeightPx * 2f)).coerceIn(0f, 1f)
                    val swipeFade = (1f - abs(swipeX.value) / (widthPx * 0.8f)).coerceIn(0f, 1f)
                    alpha = (1f - absorbed) * dismissFade * swipeFade
                }
                // Фон плоский: затемнения обложки красятся в тот же colors.background, расхождения быть не может.
                .drawBehind { drawRect(lerpColor(collapsedColor, colors.background, progress.value)) }
                .drawWithContent {
                    drawContent()
                    val a = formBlend * (1f - progress.value) // толстая рамка капсулы цвета обложки
                    if (a > 0.01f) {
                        drawRoundRect(
                            color = colors.accent.copy(alpha = a),
                            cornerRadius = CornerRadius(cornerPx()),
                            style = Stroke(width = 6.dp.toPx()) // половину съедает обрезка, видно 3 dp
                        )
                    }
                }
                .pointerInput(Unit) { detectTapGestures { } } // не пропускаем касания под плеер
                .pointerInput(capsuleDragEnabled, widthPx, heightPx, insets) {
                    if (!capsuleDragEnabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = {
                            capsuleDrag.begin(capsuleRect().topLeft)
                            velocityTracker.resetTracking()
                        },
                        onDrag = { change, delta ->
                            change.consume()
                            capsuleDrag.dragBy(delta, dragBounds) { topLeft ->
                                (topLeft + capsuleHalf - trashCenter).getDistance() < trashRadiusPx
                            }
                            // скорость считаем по позиции самой капсулы: локальные координаты пальца тут не годятся
                            capsuleDrag.offset?.let { velocityTracker.addPosition(change.uptimeMillis, it) }
                        },
                        onDragEnd = {
                            val v = velocityTracker.calculateVelocity()
                            capsuleDrag.end(
                                scope, settleBounds, screenSize, capsuleSize,
                                Offset(v.x, v.y), trashCenter - capsuleHalf, true, closePlayer
                            )
                        },
                        onDragCancel = {
                            capsuleDrag.end(
                                scope, settleBounds, screenSize, capsuleSize,
                                Offset.Zero, trashCenter - capsuleHalf, false, closePlayer
                            )
                        }
                    )
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    enabled = dragEnabled,
                    onDragStopped = { velocity -> // px/с, + вниз
                        if (queueDrag) {
                            queueDrag = false
                            val open = velocity < -FLING_VELOCITY_PX_S ||
                                    (velocity < FLING_VELOCITY_PX_S && panelProgress.value > 0.35f)
                            val progressVelocity = -velocity / sheetRect.height.coerceAtLeast(1f)
                            if (open) openPanel(PlayerPanel.Queue, progressVelocity)
                            else panelProgress.animateTo(scope, 0f, PanelSpring, initialVelocity = progressVelocity)
                            return@draggable
                        }

                        val range = collapseRange(latestCollapsedRect(), heightPx)
                        if (dismiss.value > 0f) {
                            // мини смахивают вниз: закрыть, если оттянули достаточно или резко бросили
                            val close = velocity > FLING_VELOCITY_PX_S ||
                                    (velocity > -FLING_VELOCITY_PX_S && dismiss.value > miniHeightPx * 0.5f)
                            if (close) {
                                dismiss.animateTo(
                                    scope = scope,
                                    target = heightPx - miniRect.top,
                                    spec = tween(180),
                                    onEnd = closePlayer
                                )
                            } else {
                                dismiss.animateTo(scope, 0f, spring(dampingRatio = 0.7f, stiffness = 400f))
                            }
                        } else {
                            val goExpanded = when {
                                velocity < -FLING_VELOCITY_PX_S -> true
                                velocity > FLING_VELOCITY_PX_S -> false
                                else -> progress.value > 0.5f
                            }
                            if (goExpanded) layersViewModel.expandMusicPlayer()
                            else layersViewModel.collapseMusicPlayer()
                            // напрямую: если маркер не изменился, LaunchedEffect(expanded) не сработает
                            progress.animateTo(
                                scope = scope,
                                target = if (goExpanded) 1f else 0f,
                                spec = MorphSpring,
                                initialVelocity = -velocity / range
                            )
                        }
                    }
                )
                .draggable(
                    state = horizontalState,
                    orientation = Orientation.Horizontal,
                    enabled = miniDismissEnabled,
                    onDragStopped = { velocity ->
                        val dir = when {
                            velocity < -SWIPE_FLING_PX_S -> -1
                            velocity > SWIPE_FLING_PX_S -> 1
                            swipeX.value < -widthPx * 0.25f -> -1
                            swipeX.value > widthPx * 0.25f -> 1
                            else -> 0
                        }
                        // влево - следующий, вправо - предыдущий; если трека нет, мини пружинит назад
                        val allowed = (dir < 0 && state.hasNext) || (dir > 0 && state.hasPrevious)
                        if (dir != 0 && allowed) {
                            swipeX.animateTo(scope, dir * widthPx, tween(160)) {
                                if (dir < 0) musicPlayerViewModel.skipNext() else musicPlayerViewModel.skipPrevious()
                                swipeX.snapTo(-dir * widthPx) // новый трек выезжает с противоположной стороны
                                swipeX.animateTo(scope, 0f, spring(dampingRatio = 0.8f, stiffness = 400f))
                            }
                        } else {
                            swipeX.animateTo(scope, 0f, spring(dampingRatio = 0.7f, stiffness = 400f))
                        }
                    }
                )
        ) {
            val showCollapsed by remember { derivedStateOf { progress.value < 0.99f } }
            val showExpanded by remember { derivedStateOf { progress.value > 0.01f } }
            val artInteractive by remember { derivedStateOf { progress.value > 0.99f } }
            val showMain by remember(mode) {
                derivedStateOf { mode != PlayerLayoutMode.Portrait || panelProgress.value < 0.99f }
            }

            // 1. Обложка лежит ПОД интерфейсом: кнопки поверх неё, тап по свободному месту попадает в неё.
            SharedPlayerArtwork(
                image = cover,
                onImageMissing = musicPlayerViewModel::onImageMissing,
                videoPlayer = if (lyricsOverlayShown) null else videoPlayer,
                baseRect = { baseArtRect().translate(-currentRect().topLeft) },
                zoom = zoomEffective,
                zoomSpec = zoomSpec,
                cornerPx = artCornerPx,
                blurPx = artBlurPx,
                interactive = expanded && artInteractive && panel == null,
                seekStepMs = SEEK_STEP_MS,
                scrimTopColor = colors.background,
                scrimBottomColor = colors.background,
                scrimStrength = zoomEffective,
                // в 2 panel под обложкой снизу ничего нет, нижнее затемнение не нужно
                scrimBottomStrength = { if (mode == PlayerLayoutMode.TwoPane) 0f else zoomEffective() },
                scrimFraction = if (mode == PlayerLayoutMode.TwoPane) 0.25f else 0.5f,
                bannerPadding = bannerPadding,
                onTap = {
                    when (mode) {
                        PlayerLayoutMode.Portrait, PlayerLayoutMode.TwoPane ->
                            musicPlayerViewModel.setArtworkZoomed(!musicPlayerViewModel.artworkZoomed)
                        PlayerLayoutMode.Fullscreen -> {
                            fullscreenControls = !fullscreenControls
                            fullscreenInteraction++
                        }
                    }
                },
                onSeekBy = {
                    fullscreenInteraction++
                    musicPlayerViewModel.seekBy(it)
                },
                onSwipe = { next ->
                    if (next) {
                        if (state.hasNext) musicPlayerViewModel.skipNext()
                    } else {
                        musicPlayerViewModel.skipPrevious()
                    }
                }
            )

            // 2. Свёрнутые виды
            if (showCollapsed) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = (1f - progress.value * COLLAPSED_FADE_SPEED).coerceIn(0f, 1f)
                    }
                ) {
                    if (bottomBarVisible) {
                        MiniPlayerContent(
                            track = track,
                            isPlaying = state.isPlaying,
                            positionMs = musicPlayerViewModel.positionMs,
                            durationMs = state.durationMs,
                            accent = colors.accent,
                            onTogglePlay = musicPlayerViewModel::togglePlay,
                            onClick = layersViewModel::expandMusicPlayer
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.25f)))

                        CapsulePlayerContent(
                            isPlaying = state.isPlaying,
                            onClick = layersViewModel::expandMusicPlayer
                        )
                    }
                }
            }

            // 3. Развёрнутый интерфейс
            if (showExpanded) {
                Box(
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .size(width, height) // развёрнутый вид всегда полноэкранный, карточка его «открывает»
                        .graphicsLayer { alpha = progress.value }
                ) {
                    // 3a. Затемнение заблюренного баннера под текстом (2 panel / Fullscreen)
                    if (lyricsOverlayShown) {
                        LyricsBannerScrim(
                            rect = if (mode == PlayerLayoutMode.TwoPane) twoPane.zoomFrame else fullRect,
                            alpha = lyricsOverlayProgress
                        )
                    }

                    // 3b. Обычный интерфейс; в Portrait гаснет по мере складывания в шапку
                    if (showMain) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = (1f - foldProgress() * 2f).coerceIn(0f, 1f) }
                        ) {
                            when (mode) {
                                PlayerLayoutMode.Portrait -> ExpandedPortraitContent(
                                    track = track,
                                    state = state,
                                    colors = colors,
                                    metrics = portrait,
                                    queueAvailable = layoutInfo.queueAvailable,
                                    favourite = favourite,
                                    positionMs = musicPlayerViewModel.positionMs,
                                    actions = actions
                                )
                                PlayerLayoutMode.TwoPane -> ExpandedTwoPaneContent(
                                    track = track,
                                    state = state,
                                    colors = colors,
                                    metrics = twoPane,
                                    queueAvailable = layoutInfo.queueAvailable,
                                    favourite = favourite,
                                    positionMs = musicPlayerViewModel.positionMs,
                                    actions = actions
                                )
                                PlayerLayoutMode.Fullscreen -> ExpandedFullscreenContent(
                                    track = track,
                                    state = state,
                                    colors = colors,
                                    insets = insets,
                                    favourite = favourite,
                                    controlsVisible = fullscreenControls || lyricsOverlayWanted,
                                    positionMs = musicPlayerViewModel.positionMs,
                                    actions = actions.withInteraction { fullscreenInteraction++ }
                                )
                            }
                        }
                    }

                    // 3c. Текст поверх баннера: 2 panel - левая половина, Fullscreen - между панелями управления
                    if (lyricsOverlayShown) {
                        LyricsOverlay(
                            rect = if (mode == PlayerLayoutMode.TwoPane) twoPane.lyricsRect else fullscreenLyricsRect,
                            alpha = lyricsOverlayProgress,
                            lyrics = track.lyrics,
                            positionMs = musicPlayerViewModel.positionMs,
                            onSeekTo = musicPlayerViewModel::seekTo
                        )
                    }

                    // 3d. Portrait: спрятанный интерфейс не ловит касания, сверху шапка свёрнутого плеера
                    if (mode == PlayerLayoutMode.Portrait && panelVisible) {
                        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })
                        FoldedPlayerHeader(
                            track = track,
                            isPlaying = state.isPlaying,
                            colors = colors,
                            artRect = panelMetrics.foldedArtRect,
                            insets = insets,
                            onClick = { closePanel() },
                            onTogglePlay = musicPlayerViewModel::togglePlay,
                            modifier = Modifier.graphicsLayer {
                                alpha = ((panelProgress.value - 0.5f) * 2f).coerceIn(0f, 1f)
                            }
                        )
                    }

                    // 3e. Шторка «Далее» / «Текст» (текст в шторке только в Portrait)
                    if (sheetApplicable) {
                        val corner = PlayerSheetCorner
                        val sheetShape = if (mode == PlayerLayoutMode.Portrait) {
                            RoundedCornerShape(topStart = corner, topEnd = corner)
                        } else {
                            RoundedCornerShape(topStart = corner)
                        }
                        val startPadding = (if (mode == PlayerLayoutMode.Portrait) insetLeftDp else 0.dp) + 16.dp
                        val endPadding = insetRightDp + 16.dp
                        val isQueue = shownPanel == PlayerPanel.Queue

                        Box(
                            Modifier
                                .offset { IntOffset(sheetRect.left.roundToInt(), sheetRect.top.roundToInt()) }
                                .size(
                                    with(density) { sheetRect.width.toDp() },
                                    with(density) { sheetRect.height.toDp() }
                                )
                                .graphicsLayer { translationY = (1f - panelProgress.value) * sheetRect.height }
                        ) {
                            PlayerSheetSurface(
                                shape = sheetShape,
                                title = stringResource(
                                    if (isQueue) R.string.musicNextUp else R.string.none
                                ),
                                contentColor = if (isQueue) colors.content else Color.White,
                                startPadding = startPadding,
                                endPadding = endPadding,
                                onClose = { closePanel() },
                                onDragDelta = sheetDragDelta,
                                onDragStopped = sheetDragStopped,
                                background = {
                                    if (isQueue) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .background(lerpColor(colors.background, colors.content, 0.08f))
                                        )
                                    } else {
                                        BlurredArtworkBackground(cover, Modifier.fillMaxSize())
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (isQueue) {
                                    QueuePanelContent(
                                        queue = queue,
                                        currentTrack = track,
                                        currentDurationMs = state.durationMs,
                                        colors = colors,
                                        startPadding = startPadding,
                                        endPadding = endPadding,
                                        bottomPadding = insetBottomDp + 16.dp,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    LyricsView(
                                        lyrics = track.lyrics,
                                        positionMs = musicPlayerViewModel.positionMs,
                                        onSeekTo = musicPlayerViewModel::seekTo,
                                        startPadding = startPadding,
                                        endPadding = endPadding,
                                        bottomInset = insetBottomDp,
                                        modifier = Modifier.weight(1f).fadingVerticalEdges()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────── свёрнутые виды ─────────────

@Composable
private fun MiniPlayerContent(
    track: ObjectData.Card.Music,
    isPlaying: Boolean,
    positionMs: Flow<Long>,
    durationMs: Long,
    accent: Color,
    onTogglePlay: () -> Unit,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(MiniHeight)
            .clickable(onClick = onClick)
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(MiniHeight)) // здесь лежит общая обложка
            AnimatedContent(
                targetState = track,
                contentKey = { it.id },
                transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
                modifier = Modifier
                    .weight(1f),
                label = "miniTrack"
            ) { t ->
                Column {
                    Text(
                        text = t.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = t.artistNames().joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onTogglePlay) {
                AnimatedPlayPauseIcon(
                    isPlaying = isPlaying,
                    tint = MaterialTheme.colorScheme.onSurface,
                    size = 28.dp
                )
            }
        }
        MiniProgressLine(
            positionMs = positionMs,
            durationMs = durationMs,
            color = accent,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = MiniHeight)
        )
    }
}

@Composable
private fun MiniProgressLine(
    positionMs: Flow<Long>,
    durationMs: Long,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val pos by positionMs.collectAsStateWithLifecycle(initialValue = 0L)
    val fraction = animateFloatAsState(
        targetValue = if (durationMs > 0L) (pos.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(260, easing = LinearEasing),
        label = "miniProgress"
    )
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        drawRect(trackColor)
        drawRect(color, size = Size(size.width * fraction.value, size.height))
    }
}

/**
 * Капсула: обложка (размытая) и рамка рисуются общим элементом и карточкой.
 * Здесь три белых столбика по центру: прыгают, пока играет, и замирают на паузе.
 */
@Composable
private fun CapsulePlayerContent(isPlaying: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "capsuleBars")
    val periods = intArrayOf(520, 700, 610)
    val waves = periods.mapIndexed { i, ms ->
        transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(ms, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(i * 130)
            ),
            label = "bar$i"
        )
    }
    val restFractions = floatArrayOf(0.5f, 0.85f, 0.65f) // на паузе: застывший «эквалайзер»
    val active by animateFloatAsState(if (isPlaying) 1f else 0f, tween(300), label = "barsActive")

    Box(
        Modifier
            .size(CapsuleWidth, CapsuleHeight)
//            .background(Color.Black.copy(alpha = 0.25f)) // подложка, чтобы белые столбики читались на светлой обложке
            .clickable(onClick = onClick)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val barW = 5.dp.toPx()
            val gap = 5.dp.toPx()
            val maxH = 30.dp.toPx()
            val minH = 6.dp.toPx()
            var x = (size.width - (3 * barW + 2 * gap)) / 2f
            waves.forEachIndexed { i, wave ->
                val moving = minH + (maxH - minH) * wave.value
                val rest = maxH * restFractions[i]
                val h = lerp(rest, moving, active)
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(x, (size.height - h) / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f)
                )
                x += barW + gap
            }
        }
    }
}

/** Корзина: появляется пружиной при перетаскивании капсулы, при наведении растёт и краснеет. */
@Composable
private fun TrashTarget(visible: Boolean, active: Boolean, center: Offset) {
    val size = 64.dp
    val scale by animateFloatAsState(
        targetValue = when {
            !visible -> 0f
            active -> 1.3f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "trashScale"
    )
    val background by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.error else Color.Black.copy(alpha = 0.6f),
        animationSpec = tween(150),
        label = "trashBackground"
    )
    if (scale > 0.01f) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (center.x - size.toPx() / 2f).roundToInt(),
                        (center.y - size.toPx() / 2f).roundToInt()
                    )
                }
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(background, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = DeleteIco,
                contentDescription = stringResource(R.string.musicTrashDescription),
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
