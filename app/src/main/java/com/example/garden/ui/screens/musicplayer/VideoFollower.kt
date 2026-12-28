package com.example.garden.ui.screens.musicplayer

import kotlin.math.abs

/** Отставание, с которого догонять скоростью уже долго */
private const val MAX_BEHIND_MS = 1_500L

/** Больший запас при перемотке не берём: если загрузка настолько долгая, дело в сети */
private const val MAX_SEEK_COST_MS = 15_000L

/** Глаз такую разницу не заметит */
private const val TOLERANCE_MS = 60L

/** Опережение, с которого проще остановить кадр, чем замедлять */
private const val HOLD_MS = 250L

/** Скачок звука больше этого значит, что трек перемотали */
private const val JUMP_MS = 1_500L

private const val MAX_SPEED_CHANGE = 0.25f
private const val SPEED_STEP = 0.05f

sealed interface VideoStep {
    data class Seek(val positionMs: Long) : VideoStep
    data class Play(val speed: Float) : VideoStep

    /** Кадр стоит: звук ещё не дошёл до него или играть пока нечего */
    data object Hold : VideoStep
}

/**
 * Решает, что делать видео, чтобы идти вровень со звуком.
 *
 * Перемотка занимает время: видео загружается и декодируется от ключевого кадра, а звук тем временем уходит вперёд.
 * Поэтому перематываем с запасом на прошлую задержку и не трогаем видео, пока оно загружается:
 * новая перемотка начинала бы загрузку сначала, и видео не заиграло бы никогда.
 */
class VideoFollower {

    /** Сколько обычно занимает загрузка */
    private var seekCostMs = 700L

    /** Запас, с которым перемотали в последний раз: на столько видео может законно оказаться впереди */
    private var lastLeadMs = 0L
    private var seekStartedAtMs: Long? = null

    private var lastAudioMs: Long? = null
    private var lastTickAtMs = 0L

    /** Первая загрузка: видео уже открывается с позиции [startPosition] */
    fun onLoadStarted(nowMs: Long) {
        seekStartedAtMs = nowMs
    }

    fun startPosition(audioMs: Long, isAudioPlaying: Boolean): Long {
        lastLeadMs = if (isAudioPlaying) seekCostMs else 0L
        return audioMs.coerceAtLeast(0L) + lastLeadMs
    }

    fun onReady(nowMs: Long) {
        val startedAt = seekStartedAtMs ?: return
        seekStartedAtMs = null
        val cost = nowMs - startedAt
        // опоздать хуже, чем приехать раньше: растёт запас сразу, а уменьшается постепенно
        seekCostMs = (if (cost > seekCostMs) cost else (seekCostMs + cost) / 2).coerceAtMost(MAX_SEEK_COST_MS)
    }

    fun next(
        nowMs: Long,
        audioMs: Long,
        isAudioPlaying: Boolean,
        videoMs: Long,
        durationMs: Long,
        isVideoLoading: Boolean
    ): VideoStep {
        val isJump = isJump(nowMs, audioMs, isAudioPlaying)
        lastAudioMs = audioMs
        lastTickAtMs = nowMs

        val drift = signedDistance(videoMs, audioMs, durationMs)
        return when {
            isJump && (drift < -HOLD_MS || drift > HOLD_MS) -> seek(nowMs, audioMs, isAudioPlaying, durationMs)
            isVideoLoading -> if (isAudioPlaying) VideoStep.Play(1f) else VideoStep.Hold
            drift < -MAX_BEHIND_MS || drift > lastLeadMs + MAX_BEHIND_MS -> seek(nowMs, audioMs, isAudioPlaying, durationMs)
            !isAudioPlaying || drift > HOLD_MS -> VideoStep.Hold
            abs(drift) <= TOLERANCE_MS -> VideoStep.Play(1f)
            else -> VideoStep.Play(speedFor(drift))
        }
    }

    private fun isJump(nowMs: Long, audioMs: Long, isAudioPlaying: Boolean): Boolean {
        val last = lastAudioMs ?: return false
        val expected = last + if (isAudioPlaying) nowMs - lastTickAtMs else 0L
        return abs(audioMs - expected) > JUMP_MS
    }

    private fun seek(nowMs: Long, audioMs: Long, isAudioPlaying: Boolean, durationMs: Long): VideoStep.Seek {
        val target = startPosition(audioMs, isAudioPlaying) % durationMs
        seekStartedAtMs = nowMs
        return VideoStep.Seek(target)
    }

    /** Звука у видео нет, поэтому изменение скорости незаметно */
    private fun speedFor(driftMs: Long): Float {
        val change = (-driftMs / 1_000f).coerceIn(-MAX_SPEED_CHANGE, MAX_SPEED_CHANGE)
        val steps = Math.round(change / SPEED_STEP).let { if (it == 0) (if (change > 0) 1 else -1) else it }
        return 1f + steps * SPEED_STEP
    }
}

/**
 * Насколько видео впереди звука (минус: позади). Короткое видео повторяется, поэтому расстояние считается по кругу:
 * на стыке 0 и period-10 мс это 10 мс, а не вся длина.
 */
private fun signedDistance(videoMs: Long, audioMs: Long, periodMs: Long): Long {
    val distance = Math.floorMod(videoMs - audioMs, periodMs)
    return if (distance > periodMs / 2) distance - periodMs else distance
}
