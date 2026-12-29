package com.example.garden.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Ссылка на YouTube для трека из MusicBrainz, у которого нет своей карточки. */
@Entity(tableName = "track_links")
data class TrackLinkEntity(
    @PrimaryKey
    val mbid: String,
    /** null: MusicBrainz ответил, что ссылки у него нет */
    val url: String?,
    /** Ссылку указал пользователь: она важнее той, что в MusicBrainz */
    val isManual: Boolean,
    val savedAt: Long
)
