package com.example.garden.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.garden.database.entities.TrackLinkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackLinkDao {
    @Query("SELECT * FROM track_links")
    fun observeAll(): Flow<List<TrackLinkEntity>>

    /** @param since более старые записи уже не действуют */
    @Query("SELECT * FROM track_links WHERE mbid = :mbid AND savedAt >= :since LIMIT 1")
    suspend fun get(mbid: String, since: Long): TrackLinkEntity?

    @Upsert
    suspend fun upsert(link: TrackLinkEntity)

    /** Пока MusicBrainz отвечал, ссылку мог указать пользователь: её не трогаем */
    @Transaction
    suspend fun saveFound(link: TrackLinkEntity, since: Long) {
        if (get(link.mbid, since)?.isManual != true) upsert(link)
    }

    @Query("DELETE FROM track_links WHERE mbid = :mbid")
    suspend fun delete(mbid: String)

    @Query("DELETE FROM track_links WHERE savedAt < :before")
    suspend fun deleteOld(before: Long)
}
