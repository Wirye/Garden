package com.example.garden.repository.avatars

import com.example.garden.database.entities.ImageData

/** Аватарки артистов с их каналов YouTube. Только для страницы артиста: в каруселях хватает Deezer. */
interface ArtistAvatarRepository {
    /** Только то, что уже известно, без запросов в сеть */
    suspend fun getKnown(mbid: String): ImageData?

    /** null: канала у артиста нет или узнать не удалось */
    suspend fun find(mbid: String): ImageData?

    suspend fun deleteOld()
}
