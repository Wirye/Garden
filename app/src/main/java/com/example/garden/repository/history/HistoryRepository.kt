package com.example.garden.repository.history

import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.ArtistRef

interface HistoryRepository {
    /** Открыли страницу аниме, манги, альбома, артиста или плейлиста */
    suspend fun registerOpen(card: ObjectData.Card)

    /** Засчитать прослушивание трека. Возвращает id записи: к ней потом добавляется дослушанное время */
    suspend fun registerPlay(card: ObjectData.Card.Music, listenedMs: Long): Long
    suspend fun addListened(id: Long, listenedMs: Long)

    /** Самые прослушиваемые артисты: по трекам и по открытиям их страниц */
    suspend fun getTopArtists(limit: Int): List<ArtistRef>

    suspend fun onLinked(localId: Long, externalId: String?)
    suspend fun onLocalDeleted(localId: Long)
}
