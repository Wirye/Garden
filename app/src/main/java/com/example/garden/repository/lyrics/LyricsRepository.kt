package com.example.garden.repository.lyrics

import com.example.garden.database.entities.ObjectData

interface LyricsRepository {
    /**
     * Текст из LRCLIB для трека, у которого своего текста нет. У локальной карточки он сохраняется,
     * у веб-версии остаётся в памяти.
     *
     * @param durationMs длительность из плеера: в карточке её может не быть
     */
    suspend fun findLyrics(card: ObjectData.Card.Music, durationMs: Long): String?
}
