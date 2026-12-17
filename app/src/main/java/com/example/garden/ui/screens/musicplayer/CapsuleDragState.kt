package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Угол, к которому прилипает капсула. */
enum class CapsuleAnchor(val right: Boolean, val bottom: Boolean) {
    TopLeft(false, false),
    TopRight(true, false),
    BottomLeft(false, true),
    BottomRight(true, true);

    /** bounds - допустимая область для ЛЕВОГО ВЕРХНЕГО угла капсулы. */
    fun topLeft(bounds: Rect) = Offset(
        if (right) bounds.right else bounds.left,
        if (bottom) bounds.bottom else bounds.top
    )
}

/** Насколько вперёд по броску смотрим, выбирая угол (как у мини-плеера YouTube). */
private const val PROJECTION_SECONDS = 0.18f

/** Позиция капсулы и ход перетаскивания. */
@Stable
class CapsuleDragState {
    /** Не null только пока капсулу тянут или она летит к углу; иначе позиция берётся из [anchor]. */
    var offset by mutableStateOf<Offset?>(null)
        private set

    /** Угол, в котором капсула «живёт» (по умолчанию справа внизу). */
    var anchor by mutableStateOf(CapsuleAnchor.BottomRight)
        private set

    var dragging by mutableStateOf(false)
        private set
    var overTrash by mutableStateOf(false)
        private set

    /** 0..1: капсула «втягивается» в корзину. */
    val absorb = MorphProgress(0f)

    private var job: Job? = null

    fun begin(current: Offset) {
        job?.cancel()
        job = null
        absorb.snapTo(0f)
        offset = current
        dragging = true
        overTrash = false
    }

    fun dragBy(delta: Offset, bounds: Rect, isOverTrash: (topLeft: Offset) -> Boolean) {
        val cur = offset ?: return
        val next = Offset(
            (cur.x + delta.x).coerceIn(bounds.left, bounds.right),
            (cur.y + delta.y).coerceIn(bounds.top, bounds.bottom)
        )
        offset = next
        overTrash = isOverTrash(next)
    }

    /**
     * @param settle  область для левого верхнего угла капсулы с учётом отступов; её углы и есть «края»
     * @param velocity скорость броска, px/с
     * @param trashTopLeft куда должен приехать левый верхний угол, чтобы центр капсулы лёг на корзину
     */
    fun end(
        scope: CoroutineScope,
        settle: Rect,
        screen: Size,
        capsule: Size,
        velocity: Offset,
        trashTopLeft: Offset,
        allowClose: Boolean,
        onClose: () -> Unit,
    ) {
        val cur = offset ?: run {
            dragging = false
            overTrash = false
            return
        }
        job?.cancel()
        if (allowClose && overTrash) {
            job = scope.launch {
                animate(0f, 1f, animationSpec = tween(220)) { t, _ ->
                    absorb.snapTo(t)
                    offset = lerp(cur, trashTopLeft, t)
                }
                dragging = false
                overTrash = false
                onClose()
            }
        } else {
            dragging = false
            overTrash = false

            // Куда капсула долетела бы по инерции, в ту половину экрана и прилипает (по каждой оси отдельно).
            val projected = cur + velocity * PROJECTION_SECONDS
            val centerX = projected.x + capsule.width / 2f
            val centerY = projected.y + capsule.height / 2f
            val target = when {
                centerX < screen.width / 2f && centerY < screen.height / 2f -> CapsuleAnchor.TopLeft
                centerX >= screen.width / 2f && centerY < screen.height / 2f -> CapsuleAnchor.TopRight
                centerX < screen.width / 2f -> CapsuleAnchor.BottomLeft
                else -> CapsuleAnchor.BottomRight
            }
            val targetPos = target.topLeft(settle)

            job = scope.launch {
                animate(
                    typeConverter = Offset.VectorConverter,
                    initialValue = cur,
                    targetValue = targetPos,
                    initialVelocity = velocity,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f)
                ) { v, _ -> offset = v }
                anchor = target
                offset = null // дальше позиция считается от угла, поэтому переживёт поворот экрана
            }
        }
    }
}
