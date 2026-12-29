package com.example.garden.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.garden.database.entities.ArtistAvatarEntity

@Dao
interface ArtistAvatarDao {
    /** @param since более старые записи уже не действуют */
    @Query("SELECT * FROM artist_avatars WHERE mbid = :mbid AND savedAt >= :since LIMIT 1")
    suspend fun get(mbid: String, since: Long): ArtistAvatarEntity?

    @Upsert
    suspend fun upsert(avatar: ArtistAvatarEntity)

    @Query("DELETE FROM artist_avatars WHERE savedAt < :before")
    suspend fun deleteOld(before: Long)
}
