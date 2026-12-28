package com.example.garden.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class DownloadState {
    Queued, Running, Failed,

    /** Ссылка не нашлась: загрузка ждёт, пока её впишут на странице «Загрузки» */
    NeedsLink
}

/** Что именно скачивается: от этого зависит, какое поле карточки изменится, когда загрузка закончится. */
@Serializable
sealed interface DownloadTarget {
    @Serializable
    @SerialName("episode")
    data class Episode(
        val position: Int,
        val name: String,
        val preview: ImageData,
        val voice: VoiceInfo
    ) : DownloadTarget

    @Serializable
    @SerialName("chapter")
    data class Chapter(
        val position: Int,
        val name: String,
        val number: String?,
        val volume: String?,
        val language: String,
        val group: String
    ) : DownloadTarget

    /** Сама карточка трека */
    @Serializable
    @SerialName("track")
    data object Track : DownloadTarget

    /** Трек альбома: своей карточки у него может ещё не быть, она появится после скачивания */
    @Serializable
    @SerialName("album_track")
    data class AlbumTrack(val card: ObjectData.Card.Music) : DownloadTarget
}

/** Очередь загрузок. Скачанное и отменённое сразу удаляется отсюда. */
@Entity(
    tableName = "downloads",
    indices = [Index(value = ["cardId"])]
)
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Локальная карточка, которая изменится: всегда оригинал, а не insert */
    val cardId: Long,

    /** Тип карточки, когда загрузку добавили: если он изменится, загрузка отменится */
    val elementType: ElementType,

    /** Откуда скачивать */
    val link: LinkData,
    val target: DownloadTarget,

    /** Название карточки для списка загрузок */
    val title: String,

    val state: DownloadState = DownloadState.Queued,
    val error: String? = null
) {
    /** Что именно скачивается. У трека ссылка может поменяться, поэтому по ней его не узнать */
    val itemKey: Any
        get() = when (target) {
            is DownloadTarget.Track -> target
            is DownloadTarget.AlbumTrack -> target.card.externalId ?: (target.card.id to target.card.name)
            is DownloadTarget.Episode, is DownloadTarget.Chapter -> link
        }
}
