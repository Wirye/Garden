package com.example.garden.ui.screens.musicplayer

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

val PlayerSideMargin = 24.dp
val PlayerTopBarHeight = 56.dp
val PlayerNextUpBarHeight = 56.dp
val PlayerHeaderHeight = 64.dp // блок «название + авторы»

private val ArtVerticalGap = 16.dp
private val InfoBlockBase = 244.dp // название + перемотка + кнопки
private val NoQueueBottomMargin = 16.dp
private val MinArtSide = 96.dp

/** Отступы окна в px: системные панели + вырез камеры, со всех четырёх сторон. */
@Immutable
data class PlayerInsets(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val horizontalMax: Float get() = max(left, right)
}

// ───────────── Portrait ─────────────

@Immutable
class PortraitMetrics(
    val artRect: Rect,            // квадрат обложки, координаты хоста (px)
    val insets: PlayerInsets,
    val infoBlockHeightPx: Float, // нижний блок вместе с нижним inset
    val headerBottomPx: Float,    // низ блока авторов
)

/**
 * Раскладка считается, а не измеряется: обложка живёт в хосте
 * и должна знать своё место ещё до первого кадра развёрнутого плеера.
 */
fun computePortraitMetrics(
    density: Density,
    widthPx: Float,
    heightPx: Float,
    insets: PlayerInsets,
    queueAvailable: Boolean,
): PortraitMetrics = with(density) {
    val infoPx = (InfoBlockBase + if (queueAvailable) PlayerNextUpBarHeight else NoQueueBottomMargin).toPx() + insets.bottom
    val areaTop = insets.top + PlayerTopBarHeight.toPx()
    val areaBottom = heightPx - infoPx
    val gap = ArtVerticalGap.toPx()

    // обложка по центру экрана: ограничиваем по большему боковому отступу, чтобы рамка зума была симметричной
    val widthLimit = widthPx - 2f * (insets.horizontalMax + PlayerSideMargin.toPx())
    val side = min(widthLimit, areaBottom - areaTop - 2f * gap).coerceAtLeast(MinArtSide.toPx())
    val cx = widthPx / 2f
    val cy = (areaTop + areaBottom) / 2f

    PortraitMetrics(
        artRect = Rect(Offset(cx - side / 2f, cy - side / 2f), Size(side, side)),
        insets = insets,
        infoBlockHeightPx = infoPx,
        headerBottomPx = areaBottom + PlayerHeaderHeight.toPx(),
    )
}

// ───────────── TwoPane ─────────────

@Immutable
class TwoPaneMetrics(
    val artRect: Rect,    // левая половина
    val paneRect: Rect,   // правая половина: название, перемотка, кнопки
    val zoomFrame: Rect,  // рамка зума: вся левая половина на всю высоту экрана
    val lyricsRect: Rect, // где рисуется текст поверх баннера
    val insets: PlayerInsets,
)

fun computeTwoPaneMetrics(
    density: Density,
    widthPx: Float,
    heightPx: Float,
    insets: PlayerInsets,
): TwoPaneMetrics = with(density) {
    val margin = PlayerSideMargin.toPx()
    val contentLeft = insets.left
    val contentRight = widthPx - insets.right
    val midX = (contentLeft + contentRight) / 2f
    val areaTop = insets.top + PlayerTopBarHeight.toPx()
    val areaBottom = heightPx - insets.bottom - ArtVerticalGap.toPx()

    val paneL = contentLeft + margin
    val paneR = midX - margin / 2f
    val side = min(paneR - paneL, areaBottom - areaTop).coerceAtLeast(MinArtSide.toPx())
    val cx = (paneL + paneR) / 2f
    val cy = (areaTop + areaBottom) / 2f

    TwoPaneMetrics(
        artRect = Rect(Offset(cx - side / 2f, cy - side / 2f), Size(side, side)),
        paneRect = Rect(midX + margin / 2f, areaTop, contentRight - margin, heightPx),
        zoomFrame = Rect(0f, 0f, midX, heightPx),
        lyricsRect = Rect(paneL, areaTop, paneR, heightPx - insets.bottom),
        insets = insets,
    )
}

// ───────────── формула зума ─────────────

class ArtworkZoom(val frame: Rect, val scale: Float) {
    /** Низ рамки не ниже limit (Portrait: низ блока авторов). */
    fun withBottomLimit(limit: Float) =
        ArtworkZoom(frame.copy(bottom = min(frame.bottom, limit)), scale)
}

/**
 * ФОРМУЛА ЗУМА. Меняй только здесь.
 *
 * Рамка растёт вокруг своего центра (centerX, centerY) до ширины экрана и до высоты 2·centerY,
 * то есть верх рамки упирается в верх экрана. Картинка увеличивается пропорционально настолько,
 * чтобы закрыть рамку полностью (лишнее обрезается).
 */
fun computeArtworkZoom(
    screenWidth: Float,
    centerX: Float,
    centerY: Float,
    contentWidth: Float,
    contentHeight: Float,
): ArtworkZoom {
    val frameW = screenWidth
    val frameH = 2f * centerY
    val scale = max(frameW / contentWidth, frameH / contentHeight)
    return ArtworkZoom(
        frame = Rect(Offset(centerX - frameW / 2f, centerY - frameH / 2f), Size(frameW, frameH)),
        scale = scale,
    )
}

/** Размер картинки внутри рамки: null заполняет её целиком, видео вписано с сохранением пропорции. */
private fun contentSize(base: Rect, contentAspect: Float?): Size = when {
    contentAspect == null -> base.size
    contentAspect >= base.width / base.height -> Size(base.width, base.width / contentAspect)
    else -> Size(base.height * contentAspect, base.height)
}

fun artworkZoomFor(base: Rect, screenWidthPx: Float, contentAspect: Float?): ArtworkZoom {
    val content = contentSize(base, contentAspect)
    return computeArtworkZoom(screenWidthPx, base.center.x, base.center.y, content.width, content.height)
}

fun computeTwoPaneArtworkZoom(frame: Rect, contentWidth: Float, contentHeight: Float): ArtworkZoom =
    ArtworkZoom(frame, max(frame.width / contentWidth, frame.height / contentHeight))

fun twoPaneArtworkZoomFor(base: Rect, frame: Rect, contentAspect: Float?): ArtworkZoom {
    val content = contentSize(base, contentAspect)
    return computeTwoPaneArtworkZoom(frame, content.width, content.height)
}

// ───────────── панели «Далее» / «Текст» ─────────────

val PlayerSheetCorner = 28.dp
private val FoldedArtSize = 64.dp
private val FoldedArtTop = 8.dp
private val FoldedArtStart = 16.dp
private val SheetGapBelowHeader = 12.dp

@Immutable
class PortraitPanelMetrics(
    val foldedArtRect: Rect, // куда уезжает обложка, когда открыта шторка
    val sheetRect: Rect,     // шторка: от низа шапки до низа экрана
)

fun computePortraitPanelMetrics(
    density: Density,
    widthPx: Float,
    heightPx: Float,
    insets: PlayerInsets,
): PortraitPanelMetrics = with(density) {
    val side = FoldedArtSize.toPx()
    val art = Rect(
        Offset(insets.left + FoldedArtStart.toPx(), insets.top + FoldedArtTop.toPx()),
        Size(side, side)
    )
    PortraitPanelMetrics(art, Rect(0f, art.bottom + SheetGapBelowHeader.toPx(), widthPx, heightPx))
}

/** 2 panel: шторка очереди закрывает правую половину, ниже верхней панели. */
fun computeTwoPaneSheetRect(
    density: Density,
    widthPx: Float,
    heightPx: Float,
    insets: PlayerInsets,
    twoPane: TwoPaneMetrics,
): Rect = with(density) {
    Rect(twoPane.zoomFrame.right, insets.top + PlayerTopBarHeight.toPx(), widthPx, heightPx)
}

/** Fullscreen: текст между верхней и нижней панелями управления. */
fun computeFullscreenLyricsRect(
    density: Density,
    widthPx: Float,
    heightPx: Float,
    insets: PlayerInsets,
): Rect = with(density) {
    Rect(
        insets.left + 24.dp.toPx(),
        insets.top + PlayerTopBarHeight.toPx() + 8.dp.toPx(),
        widthPx - insets.right - 24.dp.toPx(),
        heightPx - insets.bottom - 150.dp.toPx()
    )
}
