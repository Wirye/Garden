package com.example.garden.repository.trackLinks

import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.TrackLinkEntity
import kotlinx.coroutines.flow.StateFlow

/** Где трек лежит на YouTube. Порядок поиска: карточка, таблица track_links, MusicBrainz. */
interface TrackLinkRepository {
    /** Всё, что есть в таблице, по MBID. Меняется, как только ссылка нашлась или её указали */
    val links: StateFlow<Map<String, TrackLinkEntity>>

    /** Ссылка из таблицы, а если трека в ней нет, из MusicBrainz. null: ссылки нет */
    suspend fun find(mbid: String): Result<String?>

    /** Карточка с тем, что уже известно из таблицы: без запросов в сеть */
    suspend fun withKnownLink(card: ObjectData.Card.Music): ObjectData.Card.Music

    /**
     * Запомнить ссылку, которую указал пользователь: локальному треку в карточку, остальным в таблицу.
     * @return карточка с этой ссылкой
     */
    suspend fun setLink(card: ObjectData.Card.Music, videoId: String): ObjectData.Card.Music

    /** Ссылка переехала в карточку */
    suspend fun forget(mbid: String)

    suspend fun deleteOld()
}
