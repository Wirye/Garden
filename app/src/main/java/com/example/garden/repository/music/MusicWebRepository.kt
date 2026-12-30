package com.example.garden.repository.music

import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.musicplayer.ArtistRef
import com.github.wirye.listenBrainzkt.model.RadioArtist
import com.github.wirye.listenBrainzkt.model.RecordingMetadata
import com.github.wirye.listenBrainzkt.model.TagRadioRecording
import com.github.wirye.listenBrainzkt.model.TopRecording
import com.github.wirye.listenBrainzkt.model.TopReleaseGroup
import com.github.wirye.musicBrainzkt.model.Artist
import com.github.wirye.musicBrainzkt.model.Recording
import com.github.wirye.musicBrainzkt.model.ReleaseGroup
import com.github.wirye.musicBrainzkt.model.SearchResult

data class WebAlbum(
    val album: ObjectData.Card.Album,
    /** Треки самого раннего официального издания, по порядку */
    val tracks: List<ObjectData.Card.Music>
)

/** Музыка из сети: MusicBrainz, ListenBrainz и аватарки Deezer. Ответы живут в памяти, пока работает приложение. */
/** Начало ключей, под которыми запоминаются похожие артисты, для [MusicWebRepository.forget] */
const val ARTIST_RADIO_CACHE = "artistRadio:"

/** То же для популярного на всём ListenBrainz и для личных рекомендаций */
const val POPULAR_CACHE = "sitewide:"
const val RECOMMENDATIONS_CACHE = "recommendations:"

interface MusicWebRepository {
    suspend fun searchTracks(query: String, limit: Int = 15): Result<List<ObjectEntity>>
    suspend fun searchAlbums(query: String, limit: Int = 15): Result<List<ObjectEntity>>
    suspend fun searchArtists(query: String, limit: Int = 15): Result<List<ObjectEntity>>

    /** MBID артиста с таким именем, а если их несколько, самого популярного. null, если такого нет */
    suspend fun findArtistMbid(name: String, except: Collection<String> = emptyList()): Result<String?>

    /** Кого из артистов слушают больше всех; null, если это неизвестно */
    suspend fun pickMostListened(artistMbids: List<String>): String?

    /** Забыть сохранённые ответы, в запросе которых был [text]: имя или MBID. Нужно, чтобы обновить страницу */
    fun forget(text: String)

    /** Кандидаты для сопоставления локального трека */
    suspend fun findRecordings(name: String, artistName: String?, artistMbid: String? = null): Result<List<Recording>>
    suspend fun findReleaseGroups(name: String, artistName: String?): Result<List<ReleaseGroup>>

    suspend fun getRecording(mbid: String): Result<Recording>
    suspend fun getArtist(mbid: String): Result<Artist>

    /** Канал артиста на YouTube или null, если в MusicBrainz его нет */
    suspend fun getYouTubeChannel(mbid: String): Result<String?>
    suspend fun getAlbum(mbid: String): Result<WebAlbum>

    /** До 100 записей артиста сразу со ссылками */
    suspend fun getArtistRecordings(mbid: String, offset: Int = 0): Result<SearchResult<Recording>>
    suspend fun getArtistReleaseGroups(mbid: String, offset: Int = 0): Result<SearchResult<ReleaseGroup>>

    suspend fun getTopRecordings(artistMbid: String): Result<List<TopRecording>>
    /** Что за последний месяц слушали чаще всего на всём ListenBrainz. Токен не нужен */
    suspend fun getPopularRecordings(): Result<List<TopRecording>>

    /** То же про альбомы и исполнителей. Записей без MBID в ответе нет: их страницу не открыть */
    suspend fun getPopularReleaseGroups(): Result<List<TopReleaseGroup>>
    suspend fun getPopularArtists(): Result<List<ArtistRef>>

    /**
     * MBID записей, которые ListenBrainz советует владельцу токена, лучшие первыми.
     * Пусто, если советов ещё нет: их считают по прослушиваниям, отправленным в аккаунт.
     * Без токена приходит UnauthorizedException.
     */
    suspend fun getRecommendedRecordings(): Result<List<String>>

    /** Названия, исполнители и альбомы записей. Ошибка только тогда, когда не ответил ни один запрос */
    suspend fun getRecordingsMetadata(recordingMbids: List<String>): Result<Map<String, RecordingMetadata>>

    suspend fun getTopReleaseGroups(artistMbid: String): Result<List<TopReleaseGroup>>
    suspend fun getArtistRadio(artistMbid: String): Result<List<RadioArtist>>
    suspend fun getTagsRadio(tags: List<String>): Result<List<TagRadioRecording>>

    /** Исполнители записей по отдельности: в статистике ListenBrainz они слиты в одну строку вида «A & B» */
    suspend fun getRecordingArtists(recordingMbids: List<String>): Map<String, List<ArtistRef>>

    /** Обложки сразу для многих записей; у кого обложки нет, того нет и в ответе */
    suspend fun getRecordingCovers(recordingMbids: List<String>): Map<String, ImageData>

    /** Ссылка на YouTube для записи: из её url-rels или из записи-клипа. null: ссылки в MusicBrainz нет */
    suspend fun findYouTubeUrl(recordingMbid: String): Result<String?>

    /** Аватарка из Deezer или null, если такого артиста там нет */
    suspend fun getArtistAvatar(name: String): ImageData?
}
