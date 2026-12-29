package com.example.garden.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Аватарка канала YouTube. Чтобы её узнать, нужен запуск yt-dlp, поэтому ответ запоминается надолго. */
@Entity(tableName = "artist_avatars")
data class ArtistAvatarEntity(
    @PrimaryKey
    val mbid: String,
    /** null: у артиста нет канала */
    val url: String?,
    val savedAt: Long
)
