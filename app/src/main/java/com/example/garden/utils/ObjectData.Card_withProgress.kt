package com.example.garden.utils

import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.EpisodeInfo
import com.example.garden.database.entities.ObjectData

/**
 * Прогресс из плеера. Плеер помнит серии такими, какими они были при его открытии: пока он открыт, серии могли
 * скачаться, поэтому у известных серий меняется только прогресс.
 */
fun ObjectData.Card.Anime.withEpisodesProgress(episodes: List<EpisodeInfo>): ObjectData.Card.Anime {
    val saved = episodesList.associateBy { it.position }
    val updated = episodes.map { episode ->
        saved[episode.position]?.copy(positionPr = episode.positionPr, watched = episode.watched) ?: episode
    }
    val positions = updated.map { it.position }.toSet()
    return copy(episodesList = updated + episodesList.filter { it.position !in positions })
}

/** То же для читалки. Глава узнаётся по номеру, а если его нет, по месту в списке. */
fun ObjectData.Card.Manga.withChaptersProgress(chapters: List<ChapterInfo>): ObjectData.Card.Manga {
    fun ChapterInfo.key(): String = number ?: "#$position"

    val saved = chaptersList.associateBy { it.key() }
    val updated = chapters.map { chapter ->
        saved[chapter.key()]?.copy(positionPr = chapter.positionPr, read = chapter.read) ?: chapter
    }
    val keys = updated.map { it.key() }.toSet()
    return copy(chaptersList = updated + chaptersList.filter { it.key() !in keys })
}
