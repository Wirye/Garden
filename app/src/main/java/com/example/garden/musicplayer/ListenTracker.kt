package com.example.garden.musicplayer

/** Какая доля трека должна реально прозвучать */
private const val COUNTED_SHARE = 0.35

/** Сколько запусков подряд засчитываются и без прослушивания */
private const val COUNTED_LAUNCHES = 3

/**
 * Решает, засчитано ли прослушивание. Время считается по часам, пока музыка играет, поэтому перемотка в него не входит.
 *
 * @param elapsedMs монотонные часы (SystemClock.elapsedRealtime)
 */
class ListenTracker(private val elapsedMs: () -> Long) {
    private var trackKey: String? = null
    private var launches = 0
    private var counted = false

    private var listenedMs = 0L
    private var unsavedMs = 0L
    private var playingSince: Long? = null

    /**
     * Трек начался с начала.
     * @param byUser его запустил человек (карточка, «далее», «назад»), а не автопереход или повтор
     */
    fun onTrackStarted(key: String, byUser: Boolean) {
        accumulate()
        val sameTrack = key == trackKey
        launches = when {
            !byUser -> if (sameTrack) launches else 0
            sameTrack -> launches + 1
            else -> 1
        }
        trackKey = key
        counted = false
        listenedMs = 0L
        unsavedMs = 0L
        if (playingSince != null) playingSince = elapsedMs()
    }

    fun onPlayingChanged(isPlaying: Boolean) {
        accumulate()
        playingSince = if (isPlaying) elapsedMs() else null
    }

    /** true ровно один раз на запуск: трек пора засчитать. */
    fun shouldCount(durationMs: Long): Boolean {
        if (counted || trackKey == null) return false
        accumulate()
        val listenedEnough = durationMs > 0 && listenedMs >= durationMs * COUNTED_SHARE
        val launchedEnough = launches >= COUNTED_LAUNCHES
        if (!listenedEnough && !launchedEnough) return false
        counted = true
        // следующие три запуска должны накопиться заново
        if (launchedEnough) launches = 0
        return true
    }

    /** Прослушанное время, которое ещё не записано в историю. */
    fun takeUnsavedMs(): Long {
        accumulate()
        return unsavedMs.also { unsavedMs = 0L }
    }

    private fun accumulate() {
        val since = playingSince ?: return
        val now = elapsedMs()
        val delta = (now - since).coerceAtLeast(0L)
        listenedMs += delta
        unsavedMs += delta
        playingSince = now
    }
}
