package com.example.garden.repository.queue

import androidx.compose.runtime.Immutable
import androidx.paging.PagingData
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.ArtistRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Строка очереди: id строки webObjectData и карточка (локальная, если она есть). */
@Immutable
data class QueueEntry(val id: Long, val card: ObjectData.Card.Music)

/** Откуда запустили трек: от этого зависит, что встанет в очередь за ним. */
sealed interface QueueSource {
    /** Трек и рекомендации */
    data object Single : QueueSource

    /** Альбом от нажатого трека до конца, затем рекомендации */
    data class Album(val tracks: List<ObjectData.Card.Music>) : QueueSource

    /** Только треки плейлиста */
    data class Playlist(val tracks: List<ObjectData.Card.Music>) : QueueSource

    /** Радио по артисту: дальше идут рекомендации по нему, а не по первому треку */
    data class ArtistRadio(val artist: ArtistRef) : QueueSource
}

data class QueueStart(val id: Long, val positionMs: Long, val playWhenReady: Boolean)

sealed interface PlayableResult {
    data class Success(val card: ObjectData.Card.Music) : PlayableResult

    /** У трека нет ни файла, ни ссылки на YouTube */
    data object NoLink : PlayableResult
    data object NetworkError : PlayableResult
}

/** Живёт вместе с приложением, а не с экраном: очередь должна работать и при закрытом UI. */
interface QueueRepository {
    val entries: Flow<List<QueueEntry>>
    val currentId: StateFlow<Long?>

    /** В конец очереди сейчас добавляются рекомендации */
    val isLoadingMore: StateFlow<Boolean>

    /** Команда сервису: загрузить очередь и начать с этой строки */
    val starts: SharedFlow<QueueStart>

    fun getPaging(): Flow<PagingData<QueueEntry>>
    suspend fun getEntries(): List<QueueEntry>

    /** Локальная версия трека или веб-версия с найденной ссылкой */
    suspend fun resolvePlayable(card: ObjectData.Card.Music): PlayableResult

    /** Построить очередь заново и запустить. [card] должна быть из [resolvePlayable] */
    suspend fun start(card: ObjectData.Card.Music, source: QueueSource)

    /** Первый трек радио или null, если играть нечего */
    suspend fun findRadioTrack(artist: ArtistRef): ObjectData.Card.Music?

    /** У играющего трека поменяли ссылку: включить его заново, а очередь оставить */
    suspend fun onLinkChanged(card: ObjectData.Card.Music)

    suspend fun playNext(card: ObjectData.Card.Music)
    suspend fun move(id: Long, toIndex: Int)

    /** Долистали до конца: ещё одна порция рекомендаций */
    fun loadMore()

    /** Сервис сообщает, что играет другая строка */
    fun onCurrentChanged(id: Long)
    fun savePosition(positionMs: Long)
    fun getSavedPosition(): Long

    suspend fun clear()
}
