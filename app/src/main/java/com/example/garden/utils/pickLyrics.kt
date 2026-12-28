package com.example.garden.utils

import com.example.garden.appsettings.LyricsPriority
import com.example.garden.utils.matching.normalizeForMatch
import com.github.wirye.lrclibkt.model.LrclibTrack
import me.xdrop.fuzzywuzzy.FuzzySearch
import kotlin.math.abs

private const val MIN_SCORE = 70
private const val SYNCED_TOLERANCE_MS = 3_000L
private const val PLAIN_TOLERANCE_MS = 10_000L

/**
 * Текст, которому можно верить без участия человека: название и автор совпадают от 70%,
 * длительность отличается не больше чем на 3 с для синхронизированного и на 10 с для обычного.
 */
fun pickLyrics(
    results: List<LrclibTrack>,
    name: String,
    artists: List<String>,
    durationMs: Long,
    priority: LyricsPriority
): String? {
    val candidates = results
        .mapNotNull { track ->
            val nameScore = similarity(name, track.trackName)
            val artistScore = artists.maxOfOrNull { artistSimilarity(it, track.artistName) } ?: 0
            val diff = track.duration?.let { abs((it * 1000).toLong() - durationMs) }
            if (nameScore < MIN_SCORE || artistScore < MIN_SCORE || diff == null) null
            else Candidate(track, nameScore + artistScore, diff)
        }
        .sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.durationDiffMs })

    val synced = candidates
        .firstOrNull { it.durationDiffMs <= SYNCED_TOLERANCE_MS && !it.track.syncedLyrics.isNullOrBlank() }
        ?.track?.syncedLyrics
    val plain = candidates
        .firstOrNull { it.durationDiffMs <= PLAIN_TOLERANCE_MS && !it.track.plainLyrics.isNullOrBlank() }
        ?.track?.plainLyrics

    return when (priority) {
        LyricsPriority.Synced -> synced ?: plain
        LyricsPriority.Plain -> plain ?: synced
    }
}

private class Candidate(val track: LrclibTrack, val score: Int, val durationDiffMs: Long)

private fun similarity(a: String, b: String): Int {
    val left = a.normalizeForMatch()
    val right = b.normalizeForMatch()
    if (left.isEmpty() || right.isEmpty()) return 0
    return maxOf(FuzzySearch.ratio(left, right), FuzzySearch.tokenSortRatio(left, right))
}

/** В LRCLIB исполнители часто записаны одной строкой: «Ado, Jax Jones» */
private fun artistSimilarity(a: String, b: String): Int =
    maxOf(similarity(a, b), b.split(",", "&", ";", " feat. ", " ft. ").maxOf { similarity(a, it) })
