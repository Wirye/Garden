package com.example.garden.repository.lyrics

import com.example.garden.LrclibClient
import com.example.garden.appsettings.SettingsManager
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.artistNames
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.utils.isLocalId
import com.example.garden.utils.pickLyrics
import com.example.garden.utils.toLongId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap

class LyricsRepositoryImpl(
    private val objectRepository: ObjectRepository,
    private val settingsManager: SettingsManager
) : LyricsRepository {

    /** Пустая строка: уже искали и не нашли */
    private val found = ConcurrentHashMap<String, String>()

    override suspend fun findLyrics(card: ObjectData.Card.Music, durationMs: Long): String? {
        if (!card.lyrics.isNullOrBlank()) return card.lyrics
        val artists = card.artistNames()
        if (card.name.isBlank() || artists.isEmpty() || durationMs <= 0L) return null

        val priority = settingsManager.lyricsPriority.first()
        val key = "$priority:${card.externalId ?: card.id}"
        found[key]?.let { return it.ifEmpty { null } }

        val results = LrclibClient.search.searchList(trackName = card.name, artist = artists.first())
        currentCoroutineContext().ensureActive()
        // без сети ничего не запоминаем, чтобы попробовать ещё раз
        val lyrics = pickLyrics(results.getOrElse { return null }, card.name, artists, durationMs, priority)
        found[key] = lyrics.orEmpty()

        if (lyrics != null && card.id.isLocalId()) saveLyrics(card.id.toLongId(), lyrics)
        return lyrics
    }

    private suspend fun saveLyrics(localId: Long, lyrics: String) {
        val entity = objectRepository.getRawById(localId) ?: return
        val card = entity.info as? ObjectData.Card.Music ?: return
        // пока искали, пользователь мог вставить свой текст
        if (card.lyrics.isNullOrBlank()) objectRepository.justUpsertObject(entity.copy(info = card.copy(lyrics = lyrics)))
    }
}
