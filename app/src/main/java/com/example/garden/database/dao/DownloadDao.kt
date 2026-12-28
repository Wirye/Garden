package com.example.garden.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.garden.database.entities.DownloadEntity
import com.example.garden.database.entities.DownloadState
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY id ASC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    fun observe(id: Long): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE cardId = :cardId")
    suspend fun getByCard(cardId: Long): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE state = :state ORDER BY id ASC LIMIT 1")
    suspend fun getFirst(state: DownloadState): DownloadEntity?

    @Insert
    suspend fun insertAll(downloads: List<DownloadEntity>)

    /** То, что уже скачивается для этой карточки, второй раз не добавляется; неудачное заменяется */
    @Transaction
    suspend fun enqueue(cardId: Long, downloads: List<DownloadEntity>) {
        val (failed, active) = getByCard(cardId).partition { it.state == DownloadState.Failed }
        val links = downloads.map { it.link }.toSet()
        failed.filter { it.link in links }.forEach { delete(it.id) }
        val activeLinks = active.map { it.link }.toSet()
        insertAll(downloads.filter { it.link !in activeLinks }.distinctBy { it.link })
    }

    @Query("UPDATE downloads SET state = :state, error = :error WHERE id = :id")
    suspend fun updateState(id: Long, state: DownloadState, error: String? = null)

    @Query("UPDATE downloads SET state = :new, error = NULL WHERE state = :old")
    suspend fun replaceState(old: DownloadState, new: DownloadState)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun deleteAll()

    @Query("DELETE FROM downloads WHERE cardId NOT IN (SELECT id FROM objectData)")
    suspend fun deleteWithoutCards()
}
