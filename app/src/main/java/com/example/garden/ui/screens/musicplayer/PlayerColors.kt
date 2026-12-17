package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.garden.database.entities.ImageData
import com.example.garden.ui.utils.dataForModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
class PlayerColors(
    val background: Color,     // фон развёрнутого плеера
    val content: Color,        // текст и иконки
    val contentVariant: Color, // второстепенный текст
    val accent: Color,         // кнопка play, прогресс, рамка капсулы
    val onAccent: Color,       // иконка поверх accent
    val selection: Color,
)

/** Цвет обложки → тёмный фон. Яркость и насыщенность подкручиваются здесь. */
fun playerBackgroundFrom(seed: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    // серая обложка остаётся нейтральной, а не краснеет
    hsl[1] = if (hsl[1] < 0.08f) hsl[1] else hsl[1].coerceIn(0.20f, 0.60f)
    hsl[2] = 0.14f // всегда тёмный, даже если обложка светло-розовая
    return Color(ColorUtils.HSLToColor(hsl))
}

/** Яркий вариант для активных элементов и рамки капсулы. */
fun playerAccentFrom(seed: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    hsl[1] = if (hsl[1] < 0.08f) hsl[1] else hsl[1].coerceIn(0.45f, 0.90f)
    hsl[2] = 0.72f
    return Color(ColorUtils.HSLToColor(hsl))
}

@Composable
fun rememberPlayerColors(image: ImageData?): PlayerColors {
    val context = LocalContext.current

    // Старый цвет остаётся, пока грузится новая обложка: при смене трека фон перетекает, а не мигает.
    val seed by produceState<Color?>(initialValue = null, image) {
        if (image == null || image is ImageData.Resource) {
            value = null
            return@produceState
        }
        val request = ImageRequest.Builder(context)
            .data(image.dataForModel())
            .size(128)
            .allowHardware(false)
            .build()
        val bitmap = (context.imageLoader.execute(request) as? SuccessResult)
            ?.drawable?.toBitmap() ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            (palette.vibrantSwatch ?: palette.dominantSwatch ?: palette.mutedSwatch)
                ?.let { Color(it.rgb) }
        }
    }

    val s = seed
    val spec = tween<Color>(700)

    val background by animateColorAsState(
        if (s != null) playerBackgroundFrom(s) else MaterialTheme.colorScheme.background, spec, label = "playerBg"
    )

    val content by animateColorAsState(
        if (s != null) Color.White else MaterialTheme.colorScheme.onBackground, spec, label = "playerContent"
    )

    val accent by animateColorAsState(
        if (s != null) playerAccentFrom(s) else MaterialTheme.colorScheme.primary, spec, label = "playerAccent"
    )

    val selection by animateColorAsState(
        if (s != null) playerSelectionFrom(s) else MaterialTheme.colorScheme.secondaryContainer,
        spec, label = "playerSelection"
    )
    return remember(background, content, accent, selection) {
        PlayerColors(
            background = background,
            content = content,
            contentVariant = content.copy(alpha = 0.68f),
            accent = accent,
            onAccent = if (accent.luminance() > 0.4f) Color(0xFF111111) else Color.White,
            selection = selection,
        )
    }
}

/** Цвет выбранного сегмента переключателя: чуть насыщеннее и светлее фона. */
fun playerSelectionFrom(seed: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    hsl[1] = if (hsl[1] < 0.08f) hsl[1] else (hsl[1].coerceIn(0.20f, 0.60f) + 0.15f).coerceAtMost(0.80f)
    hsl[2] = 0.30f
    return Color(ColorUtils.HSLToColor(hsl))
}
