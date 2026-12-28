package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Значение minValue..maxValue. В отличие от Animatable, snapTo синхронный: палец не отстаёт,
 * а отпускание не может быть перебито запоздавшим snapTo.
 */
@Stable
class MorphProgress(
    initial: Float,
    private val maxValue: Float = 1f,
    private val minValue: Float = 0f,
) {
    var value by mutableFloatStateOf(initial)
        private set
    private var job: Job? = null

    fun snapTo(target: Float) {
        job?.cancel()
        job = null
        value = target.coerceIn(minValue, maxValue)
    }

    /** onEnd вызывается только если анимация дошла до конца (новый snapTo/animateTo её отменяет). */
    fun animateTo(
        scope: CoroutineScope,
        target: Float,
        spec: AnimationSpec<Float>,
        initialVelocity: Float = 0f,
        onEnd: (() -> Unit)? = null,
    ) {
        job?.cancel()
        job = scope.launch {
            animate(
                initialValue = value,
                targetValue = target,
                initialVelocity = initialVelocity,
                animationSpec = spec
            ) { v, _ -> value = v.coerceIn(minValue, maxValue) }
            onEnd?.invoke()
        }
    }
}
