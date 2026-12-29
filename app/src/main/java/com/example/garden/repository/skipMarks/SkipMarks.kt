package com.example.garden.repository.skipMarks

/** Отрезок видео, который плеер пропускает */
data class SkipRange(val startMs: Long, val endMs: Long)

data class SkipMarks(
    val opening: SkipRange? = null,
    val ending: SkipRange? = null
) {
    /** Отрезок, внутри которого находится [positionMs] */
    fun find(positionMs: Long): SkipRange? =
        listOfNotNull(opening, ending).firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }
}

