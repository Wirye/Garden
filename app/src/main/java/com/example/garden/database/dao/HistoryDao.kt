package com.example.garden.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.HistoryEntity

@Dao
interface HistoryDao {
    @Upsert
    suspend fun upsert(entity: HistoryEntity): Long

    @Query("SELECT * FROM history WHERE elementType = :elementType AND localId = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long, elementType: ElementType): HistoryEntity?

    @Query("SELECT * FROM history WHERE elementType = :elementType AND externalId = :externalId LIMIT 1")
    suspend fun getByExternalId(externalId: String, elementType: ElementType): HistoryEntity?

    @Query("SELECT * FROM history WHERE elementType = :elementType AND LOWER(name) = LOWER(:name)")
    suspend fun getByName(name: String, elementType: ElementType): List<HistoryEntity>

    @Query("SELECT * FROM history WHERE playCount > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    suspend fun getLatest(limit: Int): List<HistoryEntity>

    @Query("SELECT * FROM history WHERE playCount > 0 AND lastPlayedAt >= :since ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    suspend fun getMostPlayed(since: Long, limit: Int): List<HistoryEntity>

    @Query("SELECT * FROM history WHERE elementType = :elementType AND playCount > 0 ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    suspend fun getTop(elementType: ElementType, limit: Int): List<HistoryEntity>

    @Query("UPDATE history SET listenedMs = listenedMs + :listenedMs WHERE id = :id")
    suspend fun addListened(id: Long, listenedMs: Long)

    @Query("UPDATE history SET externalId = :externalId WHERE localId = :localId")
    suspend fun updateExternalId(localId: Long, externalId: String?)

    /** Локальную карточку удалили: веб-пара остаётся, а записи без неё показывать уже нечего */
    @Query("DELETE FROM history WHERE localId = :localId AND externalId IS NULL")
    suspend fun deleteOrphans(localId: Long)

    @Query("UPDATE history SET localId = NULL WHERE localId = :localId")
    suspend fun clearLocalId(localId: Long)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)
}
