package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import coil.network.HttpException
import coil.request.ImageRequest
import com.example.garden.LocalCustomColors
import com.example.garden.R
import com.example.garden.database.entities.ImageData
import com.example.garden.musicplayer.DEFAULT_VIDEO_ASPECT
import com.example.garden.musicplayer.MusicVideoSurface
import com.example.garden.musicplayer.rememberVideoAspect
import com.example.garden.ui.components.AppAsyncImage
import com.example.garden.ui.utils.dataForModel
import com.example.garden.ui.utils.dynamicPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.geometry.lerp as lerpRect

private class SeekFlash(val forward: Boolean, val id: Int)

/**
 * Единственная обложка плеера. Лежит внутри карточки хоста и едет между мини / развёрнутым / капсулой.
 * Все прямоугольники в координатах КАРТОЧКИ (хост сам вычитает её верхний левый угол).
 *
 * @param onImageMissing по адресу картинки ничего нет
 * @param baseRect  рамка без зума
 * @param zoom      0..1, прогресс зума
 * @param zoomSpec  формула зума текущего режима: (рамка без зума, пропорция видео или null) -> рамка и масштаб
 * @param scrimStrength       сила верхнего затемнения (0..1)
 * @param scrimBottomStrength сила нижнего затемнения (0..1)
 * @param scrimFraction       какую долю высоты рамки занимает каждое затемнение
 */
@Composable
fun SharedPlayerArtwork(
    image: ImageData?,
    videoPlayer: ExoPlayer?,
    baseRect: () -> Rect,
    zoom: () -> Float,
    zoomSpec: (base: Rect, contentAspect: Float?) -> ArtworkZoom,
    cornerPx: () -> Float,
    blurPx: () -> Float,
    interactive: Boolean,
    seekStepMs: Long,
    scrimTopColor: Color,
    scrimBottomColor: Color,
    scrimStrength: () -> Float,
    scrimBottomStrength: () -> Float,
    onTap: () -> Unit,
    onSeekBy: (deltaMs: Long) -> Unit,
    onSwipe: (next: Boolean) -> Unit,
    onImageMissing: (ImageData) -> Unit,
    modifier: Modifier = Modifier,
    bannerPadding: () -> Float,
    scrimFraction: Float = ZOOM_SCRIM_FRACTION,
) {
    val scope = rememberCoroutineScope()
    val swipeX = remember { Animatable(0f) }
    val swipeThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    var flash by remember { mutableStateOf<SeekFlash?>(null) }
    var flashCounter by remember { mutableIntStateOf(0) }

    val hasVideo = videoPlayer != null
    val videoAspect = videoPlayer?.let { rememberVideoAspect(it) }
    val zoomFor: (Rect) -> ArtworkZoom = { base -> zoomSpec(base, videoAspect?.value) }
    val frame: () -> Rect = {
        val base = baseRect()
        val z = zoom()
        if (z <= 0.001f) base else lerpRect(base, zoomFor(base).frame, z)
    }
    val contentScale: () -> Float = {
        val z = zoom()
        if (z <= 0.001f) 1f else lerp(1f, zoomFor(baseRect()).scale, z)
    }

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnSeekBy by rememberUpdatedState(onSeekBy)
    val currentOnSwipe by rememberUpdatedState(onSwipe)

    Box(
        modifier = modifier
            .offset {
                val f = frame()
                IntOffset(f.left.roundToInt(), f.top.roundToInt())
            }
            .layout { measurable, _ ->
                val f = frame()
                val w = f.width.roundToInt().coerceAtLeast(0)
                val h = f.height.roundToInt().coerceAtLeast(0)
                val p = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { p.place(0, 0) }
            }
            .dynamicPadding(bannerPadding)
            .graphicsLayer {
                translationX = swipeX.value * 0.6f
                shape = RoundedCornerShape(cornerPx())
                clip = true
            }
            // Жесты только в развёрнутом виде: в мини/капсуле касание проходит сквозь обложку к карточке.
            .then(
                if (interactive) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { currentOnTap() },
                                onDoubleTap = { offset ->
                                    val forward = offset.x > size.width / 2f
                                    currentOnSeekBy(if (forward) seekStepMs else -seekStepMs)
                                    flashCounter++
                                    flash = SeekFlash(forward, flashCounter)
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onHorizontalDrag = { change, dx ->
                                    change.consume()
                                    total += dx
                                    scope.launch { swipeX.snapTo(total) }
                                },
                                onDragEnd = {
                                    val d = total
                                    if (abs(d) > swipeThresholdPx) currentOnSwipe(d < 0f)
                                    scope.launch {
                                        swipeX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 400f))
                                    }
                                },
                                onDragCancel = { scope.launch { swipeX.animateTo(0f) } }
                            )
                        }
                } else Modifier
            )
    ) {
        // Содержимое лежит в рамке БАЗОВОГО размера по центру и масштабируется вокруг центра.
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val b = baseRect()
                    val f = frame()
                    val bw = b.width.roundToInt().coerceAtLeast(0)
                    val bh = b.height.roundToInt().coerceAtLeast(0)
                    val fw = f.width.roundToInt().coerceAtLeast(0)
                    val fh = f.height.roundToInt().coerceAtLeast(0)
                    val p = measurable.measure(Constraints.fixed(bw, bh))
                    layout(fw, fh) { p.place((fw - bw) / 2, (fh - bh) / 2) }
                }
                .graphicsLayer {
                    val s = contentScale()
                    scaleX = s
                    scaleY = s
                    val blur = blurPx()
                    renderEffect = if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Clamp) else null
                }
                .then(if (hasVideo) Modifier.background(Color.Black) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (videoPlayer != null) {
                MusicVideoSurface(
                    player = videoPlayer,
                    aspect = videoAspect?.value ?: DEFAULT_VIDEO_ASPECT,
                    modifier = Modifier.fillMaxSize(),
                    bannerPadding = bannerPadding
                )
            } else {
                Crossfade(targetState = image, animationSpec = tween(300), label = "artworkCrossfade") {
                    ArtworkImage(
                        image = it,
                        modifier = Modifier.fillMaxSize(),
                        bannerPadding = bannerPadding,
                        onMissing = onImageMissing
                    )
                }
            }
        }

        // Затемнения в цвет фона: сверху от верха рамки, снизу до низа рамки.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val top = scrimStrength()
                    val bottom = scrimBottomStrength()
                    val h = size.height
                    val fade = h * scrimFraction
                    if (top > 0.001f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                *easedScrim(scrimTopColor, top, fromOpaque = true),
                                startY = 0f,
                                endY = fade
                            ),
                            size = Size(size.width, fade)
                        )
                    }
                    if (bottom > 0.001f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                *easedScrim(scrimBottomColor, bottom, fromOpaque = false),
                                startY = h - fade,
                                endY = h
                            ),
                            topLeft = Offset(0f, h - fade),
                            size = Size(size.width, fade)
                        )
                    }
                }
        )
        SeekFlashOverlay(flash, seekStepMs)
    }
}

private const val ZOOM_SCRIM_FRACTION = 0.5f

/** Градиент по smoothstep: без заметного «излома» на границах. */
private fun easedScrim(color: Color, strength: Float, fromOpaque: Boolean): Array<Pair<Float, Color>> =
    Array(7) { i ->
        val t = i / 6f
        val s = t * t * (3f - 2f * t)
        t to color.copy(alpha = strength * if (fromOpaque) 1f - s else s)
    }

/**
 * Запрос картинки фиксированного размера: при зуме обложка остаётся чёткой и не перезагружается.
 * Для миниатюр (строки очереди) передавай маленький maxSizePx.
 */
@Composable
internal fun ArtworkImage(
    image: ImageData?,
    modifier: Modifier,
    maxSizePx: Int = 1440,
    bannerPadding: () -> Float,
    onMissing: (ImageData) -> Unit = {}
) {
    if (image == null || image is ImageData.Resource) {
        AppAsyncImage(imageData = image, modifier = modifier)
    } else {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(image.dataForModel())
                .size(maxSizePx)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(LocalCustomColors.current.placeholder),
            error = ColorPainter(LocalCustomColors.current.placeholder),
            onError = { state ->
                // без сети картинка просто не загрузилась, а 404 значит, что её нет
                if ((state.result.throwable as? HttpException)?.response?.code == 404) onMissing(image)
            },
            modifier = modifier
                .dynamicPadding(bannerPadding)
        )
    }
}

@Composable
private fun SeekFlashOverlay(event: SeekFlash?, stepMs: Long) {
    val alpha = remember { Animatable(0f) }
    var last by remember { mutableStateOf<SeekFlash?>(null) }
    LaunchedEffect(event) {
        if (event != null) {
            last = event
            alpha.snapTo(1f)
            delay(300.milliseconds)
            alpha.animateTo(0f, tween(300))
        }
    }
    val e = last ?: return
    Box(Modifier.fillMaxSize()) {
        Text(
            text = stringResource(
                if (e.forward) R.string.musicSeekFlashForward else R.string.musicSeekFlashBack,
                (stepMs / 1000L).toInt()
            ),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier
                .align(if (e.forward) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 24.dp)
                .graphicsLayer { this.alpha = alpha.value }
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
