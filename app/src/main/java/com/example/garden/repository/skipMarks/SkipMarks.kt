package com.example.garden.repository.skipMarks

import com.github.wirye.anilibriakt.model.Episode

/** Отрезок видео, который плеер пропускает */
data class SkipRange(val startMs: Long, val endMs: Long)

data class SkipMarks(
    val opening: SkipRange? = null,
    val ending: SkipRange? = null
)

/** AniLibria отдаёт время в секундах. */
fun Episode.toSkipMarks(): SkipMarks = SkipMarks(
    opening = skipRange(opening?.start, opening?.end),
    ending = skipRange(ending?.start, ending?.end)
)

private fun skipRange(startSeconds: Long?, endSeconds: Long?): SkipRange? {
    if (startSeconds == null || endSeconds == null || endSeconds <= startSeconds) return null
    return SkipRange(startSeconds * 1000, endSeconds * 1000)
}
