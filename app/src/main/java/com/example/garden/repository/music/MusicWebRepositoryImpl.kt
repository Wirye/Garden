package com.example.garden.repository.music

import android.util.Log
import android.util.LruCache
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.utils.UserMessages
import com.example.garden.utils.albumCoverUrl
import com.example.garden.utils.earliestOfficial
import com.example.garden.utils.matching.allNames
import com.example.garden.utils.matching.dominantScript
import com.example.garden.utils.matching.matchesAny
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.musicVideoRecordingId
import com.example.garden.utils.toAlbumCard
import com.example.garden.utils.toArtistRefs
import com.example.garden.utils.toMusicCard
import com.example.garden.utils.toObjectEntity
import com.example.garden.utils.youTubeChannel
import com.example.garden.utils.youTubeUrl
import com.github.wirye.listenBrainzkt.ListenBrainzClient
import com.github.wirye.listenBrainzkt.exception.ListenBrainzException
import com.github.wirye.listenBrainzkt.model.ArtistRadioRecording
import com.github.wirye.listenBrainzkt.model.RadioArtist
import com.github.wirye.listenBrainzkt.model.RecordingMetadata
import com.github.wirye.listenBrainzkt.model.ReleaseGroupInfo
import com.github.wirye.listenBrainzkt.model.TagRadioRecording
import com.github.wirye.listenBrainzkt.model.TopArtist
import com.github.wirye.listenBrainzkt.model.TopRecording
import com.github.wirye.listenBrainzkt.model.TopReleaseGroup
import com.github.wirye.listenBrainzkt.model.TopReleaseGroupArtist
import com.github.wirye.listenBrainzkt.model.coverArtUrl
import com.github.wirye.musicBrainzkt.MusicBrainzClient
import com.github.wirye.musicBrainzkt.exception.MusicBrainzException
import com.github.wirye.musicBrainzkt.model.Artist
import com.github.wirye.musicBrainzkt.model.ArtistInclude
import com.github.wirye.musicBrainzkt.model.Recording
import com.github.wirye.musicBrainzkt.model.RecordingInclude
import com.github.wirye.musicBrainzkt.model.RelationInclude
import com.github.wirye.musicBrainzkt.model.ReleaseGroup
import com.github.wirye.musicBrainzkt.model.ReleaseGroupInclude
import com.github.wirye.musicBrainzkt.model.ReleaseInclude
import com.github.wirye.musicBrainzkt.model.SearchResult
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLPathPart
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val CACHE_SIZE = 300
private const val PAGE_SIZE = 100
private const val ARTISTS_LIMIT = 50

/** Сколько одноимённых артистов сравнивать: на каждого уходит запрос */
private const val MAX_NAMESAKES = 8
private const val MAX_OWN_RECORDINGS = 1000
private const val MAX_TOP_RECORDINGS = 100
private const val LISTENBRAINZ_URL = "https://api.listenbrainz.org/1/"
private const val POPULAR_PARAMS = "range=month&count=100"
private const val MAX_RECOMMENDATIONS = 100

@Serializable
private data class SitewideRecordings(val payload: Payload) {
    @Serializable
    data class Payload(val recordings: List<Entry> = emptyList())

    @Serializable
    data class Entry(
        @SerialName("recording_mbid") val recordingMbid: String? = null,
        @SerialName("track_name") val trackName: String? = null,
        @SerialName("artist_name") val artistName: String? = null,
        @SerialName("artist_mbids") val artistMbids: List<String>? = null,
        @SerialName("release_name") val releaseName: String? = null,
        @SerialName("release_mbid") val releaseMbid: String? = null,
        @SerialName("caa_id") val caaId: Long? = null,
        @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
        @SerialName("listen_count") val listenCount: Long? = null
    )

    fun toTopRecordings(): List<TopRecording> = payload.recordings.mapNotNull { entry ->
        TopRecording(
            // без id не найти ссылку на YouTube
            recordingMbid = entry.recordingMbid?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
            recordingName = entry.trackName ?: return@mapNotNull null,
            artistMbids = entry.artistMbids.orEmpty(),
            artistName = entry.artistName,
            releaseMbid = entry.releaseMbid?.takeIf { it.isNotBlank() },
            releaseName = entry.releaseName,
            caaId = entry.caaId,
            caaReleaseMbid = entry.caaReleaseMbid,
            totalListenCount = entry.listenCount
        )
    }
}

@Serializable
private data class SitewideReleaseGroups(val payload: Payload) {
    @Serializable
    data class Payload(@SerialName("release_groups") val releaseGroups: List<Entry> = emptyList())

    @Serializable
    data class Entry(
        @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
        @SerialName("release_group_name") val releaseGroupName: String? = null,
        @SerialName("artist_name") val artistName: String? = null,
        @SerialName("artist_mbids") val artistMbids: List<String>? = null,
        @SerialName("caa_id") val caaId: Long? = null,
        @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
        @SerialName("listen_count") val listenCount: Long? = null
    )

    fun toTopReleaseGroups(): List<TopReleaseGroup> = payload.releaseGroups.mapNotNull { entry ->
        TopReleaseGroup(
            releaseGroupMbid = entry.releaseGroupMbid?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
            releaseGroup = ReleaseGroupInfo(
                name = entry.releaseGroupName ?: return@mapNotNull null,
                caaId = entry.caaId,
                caaReleaseMbid = entry.caaReleaseMbid
            ),
            artist = TopReleaseGroupArtist(
                name = entry.artistName,
                // если исполнителей несколько, их имена слиты в одну строку и к MBID их не привязать
                artists = entry.artistMbids?.singleOrNull()
                    ?.let { listOf(TopArtist(artistMbid = it, creditName = entry.artistName)) }
                    .orEmpty()
            ),
            totalListenCount = entry.listenCount
        )
    }.distinctBy { it.releaseGroupMbid }
}

@Serializable
private data class SitewideArtists(val payload: Payload) {
    @Serializable
    data class Payload(val artists: List<Entry> = emptyList())

    @Serializable
    data class Entry(
        @SerialName("artist_mbid") val artistMbid: String? = null,
        @SerialName("artist_name") val artistName: String? = null
    )

    /** Без MBID здесь приходят «артисты» вроде «A, B»: это не один исполнитель */
    fun toArtistRefs(): List<ArtistRef> = payload.artists.mapNotNull { entry ->
        ArtistRef(
            name = entry.artistName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
            musicBrainzId = entry.artistMbid?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        )
    }.distinctBy { it.musicBrainzId }
}

@Serializable
private data class TokenInfo(
    val valid: Boolean = false,
    @SerialName("user_name") val userName: String? = null
)

@Serializable
private data class RecommendedRecordings(val payload: Payload) {
    @Serializable
    data class Payload(val mbids: List<Entry> = emptyList())

    @Serializable
    data class Entry(@SerialName("recording_mbid") val recordingMbid: String? = null)
}

/** Этапы загрузки, а сами запросы и ответы пишутся с тегами MusicBrainz и ListenBrainz */
const val MUSIC_LOG_TAG = "GardenMusic"

class MusicWebRepositoryImpl(
    private val musicBrainz: () -> MusicBrainzClient,
    private val listenBrainz: () -> ListenBrainzClient,
    private val messages: UserMessages,
    /** Токен ListenBrainz или null, если пользователь его не указал */
    private val getListenBrainzToken: suspend () -> String?
) : MusicWebRepository {

    /** Для запросов, которых нет в listenBrainz-kt */
    private val httpClient by lazy { createLoggingHttpClient("ListenBrainz") ?: HttpClient() }
    private val json = Json { ignoreUnknownKeys = true }

    private val cache = LruCache<String, Any>(CACHE_SIZE)
    private val locks = ConcurrentHashMap<String, Mutex>()

    /** Клипы треков, у которых нет своей ссылки: MBID трека → MBID записи-клипа. Пришли вместе с альбомом или артистом */
    private val clips = ConcurrentHashMap<String, String>()

    private fun rememberClip(recording: Recording) {
        if (recording.relations.youTubeUrl() != null) return
        recording.relations.musicVideoRecordingId()?.let { clips[recording.id] = it }
    }

    private val musicBrainzRetry = RequestRetry("MusicBrainz")
    private val listenBrainzRetry = RequestRetry("ListenBrainz")
    private val deezerRetry = RequestRetry("Deezer")

    private suspend fun <T> musicBrainz(name: String, request: suspend MusicBrainzClient.() -> Result<T>): Result<T> =
        musicBrainzRetry.run(name) { musicBrainz().request() }

    private suspend fun <T> listenBrainz(name: String, request: suspend ListenBrainzClient.() -> Result<T>): Result<T> =
        listenBrainzRetry.run(name) { listenBrainz().request() }

    override fun forget(text: String) {
        if (text.isBlank()) return
        val normalized = text.normalizeForMatch()
        cache.snapshot().keys
            .filter { it.contains(text, ignoreCase = true) || it.contains(normalized) }
            .forEach { cache.remove(it) }
    }

    /** Успешный ответ запоминается; одинаковые запросы, пришедшие одновременно, не повторяются. */
    private suspend fun <T : Any> cached(key: String, request: suspend () -> Result<T>): Result<T> =
        locks.getOrPut(key) { Mutex() }.withLock {
            @Suppress("UNCHECKED_CAST")
            (cache.get(key) as T?)?.let { return@withLock Result.success(it) }
            val result = request()
            // библиотеки ловят и отмену корутины: такую «ошибку» отдавать дальше нельзя
            currentCoroutineContext().ensureActive()
            result.onSuccess { cache.put(key, it) }
        }

    /** ListenBrainz без токена отвечает 401: об этом нужно сказать пользователю, а не молча остаться без данных. */
    private suspend fun <T : Any> cachedListenBrainz(key: String, request: suspend () -> Result<T>): Result<T> =
        cached(key, request).onFailure {
            if (it is ListenBrainzException.UnauthorizedException) messages.listenBrainzTokenNeeded()
        }

    override suspend fun searchTracks(query: String, limit: Int): Result<List<ObjectEntity>> {
        val text = query.escapeLucene()
        return cached("searchTracks:$query:$limit") {
            musicBrainz("searchTracks $query") {
                search.searchRecordingsByQuery("recording:($text)^2 OR artist:($text)", limit)
            }.map { it.items.mapIndexed { index, recording -> recording.toObjectEntity(index) } }
        }
    }

    override suspend fun searchAlbums(query: String, limit: Int): Result<List<ObjectEntity>> {
        val text = query.escapeLucene()
        return cached("searchAlbums:$query:$limit") {
            musicBrainz("searchAlbums $query") {
                search.searchReleaseGroups("releasegroup:($text)^2 OR artist:($text)", limit)
            }.map { it.items.mapIndexed { index, group -> group.toObjectEntity(index) } }
        }
    }

    override suspend fun searchArtists(query: String, limit: Int): Result<List<ObjectEntity>> =
        findArtists(query).map { artists ->
            artists.take(limit).mapIndexed { index, artist -> artist.toObjectEntity(index) }
        }

    /**
     * Артисты, у которых имя или алиас совпали с [query] целиком, стоят первыми. Берём с запасом:
     * у короткого имени вроде Ado десятки похожих, и нужный артист может не попасть в первые 15.
     */
    private suspend fun findArtists(query: String): Result<List<Artist>> {
        val text = query.escapeLucene()
        return cached("searchArtists:$query") {
            musicBrainz("searchArtists $query") { search.searchArtists("artist:($text) OR alias:($text)", ARTISTS_LIMIT) }
                .map { result ->
                    // среди одноимённых известнее обычно тот, у кого больше тегов и алиасов
                    val (exact, others) = result.items.partition { query.matchesAny(it.allNames()) }
                    exact.sortedByDescending { it.tags.orEmpty().size + it.aliases.orEmpty().size } + others
                }
        }
    }

    override suspend fun findArtistMbid(name: String, except: Collection<String>): Result<String?> =
        findArtists(name).map { artists ->
            val namesakes = artists.filter { it.id !in except && name.matchesAny(it.allNames()) }.map { it.id }
            val picked = if (namesakes.size > 1) pickMostListened(namesakes) else null
            Log.d(MUSIC_LOG_TAG, "Артист «$name»: одноимённых ${namesakes.size}, выбран ${picked ?: namesakes.firstOrNull()}")
            picked ?: namesakes.firstOrNull()
        }

    override suspend fun pickMostListened(artistMbids: List<String>): String? = coroutineScope {
        artistMbids.distinct().take(MAX_NAMESAKES)
            .map { mbid ->
                async { mbid to getOwnRecordings(mbid).getOrNull().orEmpty().sumOf { it.totalListenCount ?: 0L } }
            }
            .awaitAll()
            .maxByOrNull { (_, listens) -> listens }
            ?.takeIf { (_, listens) -> listens > 0L }
            ?.first
    }

    /** Записи самого артиста по убыванию прослушиваний. Берутся из радио: ему, в отличие от popularity, не нужен токен. */
    private suspend fun getOwnRecordings(artistMbid: String): Result<List<ArtistRadioRecording>> =
        cached("ownRecordings:$artistMbid") {
            listenBrainz("artistRadio $artistMbid") {
                radio.getArtistRadio(artistMbid, maxSimilarArtists = 0, maxRecordingsPerArtist = MAX_OWN_RECORDINGS)
            }.map { artists ->
                artists.firstOrNull { it.mbid == artistMbid }?.recordings.orEmpty()
                    .sortedByDescending { it.totalListenCount ?: 0L }
            }
        }

    override suspend fun findRecordings(
        name: String,
        artistName: String?,
        artistMbid: String?
    ): Result<List<Recording>> = cached("findRecordings:$name:$artistName:$artistMbid") {
        musicBrainz("findRecordings $name") {
            search.searchRecordings(
                title = name,
                artist = artistName.takeIf { artistMbid == null },
                limit = 25,
                artistMbid = artistMbid
            )
        }.map { it.items }
    }

    override suspend fun findReleaseGroups(name: String, artistName: String?): Result<List<ReleaseGroup>> =
        cached("findReleaseGroups:$name:$artistName") {
            val artist = artistName?.let { " AND artist:\"${it.escapeQuotes()}\"" }.orEmpty()
            musicBrainz("findReleaseGroups $name") {
                search.searchReleaseGroups("releasegroup:\"${name.escapeQuotes()}\"$artist", 10)
            }.map { it.items }
        }

    override suspend fun getRecording(mbid: String): Result<Recording> = cached("recording:$mbid") {
        musicBrainz("recording $mbid") {
            lookup.getRecording(
                mbid = mbid,
                include = setOf(
                    RecordingInclude.ARTIST_CREDITS,
                    RecordingInclude.RELEASES,
                    RecordingInclude.RELEASE_GROUPS,
                    RecordingInclude.ALIASES,
                    RecordingInclude.GENRES
                ),
                relations = setOf(RelationInclude.URL_RELS, RelationInclude.RECORDING_RELS)
            )
        }
    }

    override suspend fun getArtist(mbid: String): Result<Artist> = cached("artist:$mbid") {
        musicBrainz("artist $mbid") {
            lookup.getArtist(
                mbid = mbid,
                include = setOf(ArtistInclude.ALIASES, ArtistInclude.GENRES, ArtistInclude.URL_RELS)
            )
        }
    }

    override suspend fun getYouTubeChannel(mbid: String): Result<String?> =
        getArtist(mbid).map { it.relations.youTubeChannel() }

    override suspend fun getAlbum(mbid: String): Result<WebAlbum> = cached("album:$mbid") {
        runCatching {
            val group = musicBrainz("releaseGroup $mbid") {
                lookup.getReleaseGroup(
                    mbid = mbid,
                    include = setOf(ReleaseGroupInclude.RELEASES, ReleaseGroupInclude.ARTIST_CREDITS)
                )
            }.getOrThrow()
            // в lookup приходит не больше 25 изданий; если их больше, нужное ищем через browse
            val releases = group.releases.orEmpty().let { included ->
                if (included.size < 25) included
                else musicBrainz("releases $mbid") { browse.getReleasesByReleaseGroup(mbid, limit = PAGE_SIZE) }.getOrNull()?.items ?: included
            }
            val album = group.toAlbumCard()
            val release = releases.earliestOfficial()?.let {
                musicBrainz("release ${it.id}") {
                    lookup.getRelease(
                        mbid = it.id,
                        include = setOf(
                            ReleaseInclude.RECORDINGS,
                            ReleaseInclude.ARTIST_CREDITS,
                            ReleaseInclude.RECORDING_LEVEL_RELS,
                            ReleaseInclude.URL_RELS
                        )
                    )
                }.getOrThrow()
            }
            val tracks = release?.media.orEmpty().flatMap { it.allTracks.orEmpty() }
                .mapNotNull { track ->
                    val recording = track.recording ?: return@mapNotNull null
                    rememberClip(recording)
                    val card = recording.toMusicCard(linksLoaded = true)
                    card.copy(
                        name = track.title ?: card.name,
                        authors = (track.artistCredit ?: recording.artistCredit ?: group.artistCredit).toArtistRefs(),
                        durationMs = recording.length ?: track.length,
                        image = album.image
                    )
                }
                .mapIndexed { index, card -> card.copy(position = index) }
            WebAlbum(album, tracks)
        }
    }

    override suspend fun getArtistRecordings(mbid: String, offset: Int): Result<SearchResult<Recording>> =
        cached("artistRecordings:$mbid:$offset") {
            musicBrainz("artistRecordings $mbid $offset") {
                browse.getRecordingsByArtist(
                    artistMbid = mbid,
                    include = setOf(RecordingInclude.ARTIST_CREDITS, RecordingInclude.GENRES),
                    limit = PAGE_SIZE,
                    offset = offset,
                    relations = setOf(RelationInclude.URL_RELS, RelationInclude.RECORDING_RELS)
                )
            }.map { page -> page.copy(items = page.items.withClipLinks().onEach(::rememberClip)) }
        }

    /** Клипы самого артиста часто приходят на той же странице: их ссылки достаются трекам без новых запросов */
    private fun List<Recording>.withClipLinks(): List<Recording> {
        val byId = associateBy { it.id }
        return map { recording ->
            if (recording.relations.youTubeUrl() != null) return@map recording
            val clip = recording.relations.musicVideoRecordingId()?.let { byId[it] } ?: return@map recording
            recording.copy(relations = recording.relations.orEmpty() + clip.relations.orEmpty().filter { it.url != null })
        }
    }

    override suspend fun getArtistReleaseGroups(mbid: String, offset: Int): Result<SearchResult<ReleaseGroup>> =
        cached("artistReleaseGroups:$mbid:$offset") {
            musicBrainz("artistReleaseGroups $mbid $offset") {
                browse.getReleaseGroupsByArtist(
                    artistMbid = mbid,
                    include = setOf(ReleaseGroupInclude.ARTIST_CREDITS),
                    type = "album|ep|single",
                    limit = PAGE_SIZE,
                    offset = offset
                )
            }
        }

    override suspend fun getTopRecordings(artistMbid: String): Result<List<TopRecording>> =
        cached("topRecordings:$artistMbid") {
            listenBrainz("topRecordings $artistMbid") { popularity.getTopRecordingsForArtist(artistMbid) }
                .takeIf { !it.getOrNull().isNullOrEmpty() }
                ?: getTopRecordingsFromRadio(artistMbid)
        }

    /** Без токена: порядок даёт радио, а названия и обложки метаданные. Самую популярную запись радио не отдаёт. */
    private suspend fun getTopRecordingsFromRadio(artistMbid: String): Result<List<TopRecording>> =
        getOwnRecordings(artistMbid).map { recordings ->
            val top = recordings.take(MAX_TOP_RECORDINGS)
            val metadata = getMetadata(top.map { it.recordingMbid })
            top.mapNotNull { recording ->
                val info = metadata[recording.recordingMbid] ?: return@mapNotNull null
                TopRecording(
                    recordingMbid = recording.recordingMbid,
                    recordingName = info.recording?.name ?: return@mapNotNull null,
                    artistMbids = info.artist?.artists.orEmpty().mapNotNull { it.artistMbid },
                    artistName = info.artist?.name ?: recording.artistName,
                    length = info.recording?.length,
                    releaseMbid = info.release?.mbid,
                    releaseName = info.release?.name,
                    caaId = info.release?.caaId,
                    caaReleaseMbid = info.release?.caaReleaseMbid,
                    totalListenCount = recording.totalListenCount
                )
            }
        }

    override suspend fun getRecordingsMetadata(recordingMbids: List<String>): Result<Map<String, RecordingMetadata>> {
        val responses = recordingMbids.distinct().chunked(50).map { chunk ->
            listenBrainz("metadata ${chunk.size}") { metadata.getRecordings(chunk) }
        }
        if (responses.isNotEmpty() && responses.all { it.isFailure }) return responses.first()
        return Result.success(responses.flatMap { it.getOrNull().orEmpty().toList() }.toMap())
    }

    private suspend fun getMetadata(recordingMbids: List<String>): Map<String, RecordingMetadata> =
        getRecordingsMetadata(recordingMbids).getOrNull().orEmpty()

    /**
     * Для запросов, которых нет в listenBrainz-kt.
     *
     * @return тело ответа или null, если отдавать пока нечего: 204, статистику или рекомендации ещё не посчитали
     */
    private suspend fun getFromListenBrainz(path: String, token: String? = null): Result<String?> =
        listenBrainzRetry.run(path) {
            runCatching {
                val response = httpClient.get(LISTENBRAINZ_URL + path) {
                    if (token != null) header("Authorization", "Token $token")
                }
                when (val status = response.status.value) {
                    200 -> response.bodyAsText()
                    204 -> null
                    401 -> throw ListenBrainzException.UnauthorizedException("")
                    429 -> throw ListenBrainzException.RateLimitException(
                        response.headers["X-RateLimit-Reset-In"]?.toLongOrNull()
                    )
                    else -> throw ListenBrainzException.ServerErrorException(status)
                }
            }
        }

    override suspend fun getPopularRecordings(): Result<List<TopRecording>> = cached("${POPULAR_CACHE}recordings") {
        getFromListenBrainz("stats/sitewide/recordings?$POPULAR_PARAMS").mapCatching { body ->
            body?.let { json.decodeFromString(SitewideRecordings.serializer(), it).toTopRecordings() }.orEmpty()
        }
    }

    override suspend fun getPopularReleaseGroups(): Result<List<TopReleaseGroup>> = cached("${POPULAR_CACHE}albums") {
        getFromListenBrainz("stats/sitewide/release-groups?$POPULAR_PARAMS").mapCatching { body ->
            body?.let { json.decodeFromString(SitewideReleaseGroups.serializer(), it).toTopReleaseGroups() }.orEmpty()
        }
    }

    override suspend fun getPopularArtists(): Result<List<ArtistRef>> = cached("${POPULAR_CACHE}artists") {
        getFromListenBrainz("stats/sitewide/artists?$POPULAR_PARAMS").mapCatching { body ->
            body?.let { json.decodeFromString(SitewideArtists.serializer(), it).toArtistRefs() }.orEmpty()
        }
    }

    override suspend fun getRecommendedRecordings(): Result<List<String>> {
        val token = getListenBrainzToken()
        // у другого токена другой владелец: чужие рекомендации из памяти не берём
        return cachedListenBrainz("$RECOMMENDATIONS_CACHE${token.hashCode()}") {
            if (token == null) Result.failure(ListenBrainzException.UnauthorizedException("токен не указан"))
            else loadRecommendations(token)
        }
    }

    /** Рекомендации запрашиваются по имени пользователя, а узнать его можно по токену */
    private suspend fun loadRecommendations(token: String): Result<List<String>> {
        val info = getFromListenBrainz("validate-token", token)
            .mapCatching { json.decodeFromString(TokenInfo.serializer(), it.orEmpty()) }
            .getOrElse { return Result.failure(it) }
        val userName = info.userName?.takeIf { info.valid && it.isNotBlank() }
            ?: return Result.failure(ListenBrainzException.UnauthorizedException("токен неверный"))

        val path = "cf/recommendation/user/${userName.encodeURLPathPart()}/recording?count=$MAX_RECOMMENDATIONS"
        return getFromListenBrainz(path, token).mapCatching { body ->
            body?.let { json.decodeFromString(RecommendedRecordings.serializer(), it) }
                ?.payload?.mbids.orEmpty()
                .mapNotNull { entry -> entry.recordingMbid?.takeIf { it.isNotBlank() } }
                .distinct()
        }
    }

    override suspend fun getTopReleaseGroups(artistMbid: String): Result<List<TopReleaseGroup>> =
        cachedListenBrainz("topReleaseGroups:$artistMbid") {
            listenBrainz("topReleaseGroups $artistMbid") { popularity.getTopReleaseGroupsForArtist(artistMbid) }
        }

    override suspend fun getArtistRadio(artistMbid: String): Result<List<RadioArtist>> =
        cachedListenBrainz("$ARTIST_RADIO_CACHE$artistMbid") {
            listenBrainz("similarArtists $artistMbid") {
                radio.getArtistRadio(artistMbid, maxSimilarArtists = 15, maxRecordingsPerArtist = 20)
            }
        }

    // не кешируется: каждый запрос даёт новую случайную подборку
    override suspend fun getTagsRadio(tags: List<String>): Result<List<TagRadioRecording>> =
        listenBrainz("tagsRadio $tags") { radio.getTagsRadio(tags, count = 50) }.onFailure {
            if (it is ListenBrainzException.UnauthorizedException) messages.listenBrainzTokenNeeded()
        }

    override suspend fun getRecordingArtists(recordingMbids: List<String>): Map<String, List<ArtistRef>> =
        getMetadata(recordingMbids).mapValues { (_, metadata) ->
            metadata.artist?.artists.orEmpty().mapNotNull { artist ->
                artist.name?.takeIf { it.isNotBlank() }?.let { ArtistRef(it, artist.artistMbid) }
            }
        }.filterValues { it.isNotEmpty() }

    override suspend fun getRecordingCovers(recordingMbids: List<String>): Map<String, ImageData> =
        getMetadata(recordingMbids).mapNotNull { (mbid, metadata) ->
            val release = metadata.release ?: return@mapNotNull null
            val url = coverArtUrl(release.caaReleaseMbid, release.caaId)
                ?: release.releaseGroupMbid?.let { albumCoverUrl(it) }
                ?: return@mapNotNull null
            mbid to ImageData.Url(url)
        }.toMap()

    override suspend fun findYouTubeUrl(recordingMbid: String): Result<String?> {
        clips[recordingMbid]?.let { clip -> return getRecording(clip).map { it.relations.youTubeUrl() } }
        val recording = getRecording(recordingMbid).getOrElse { return Result.failure(it) }
        recording.relations.youTubeUrl()?.let { return Result.success(it) }
        val videoId = recording.relations.musicVideoRecordingId() ?: return Result.success(null)
        return getRecording(videoId).map { it.relations.youTubeUrl() }
    }

    override suspend fun getArtistAvatar(name: String): ImageData? {
        if (name.isBlank()) return null
        val url = cached("avatar:${name.normalizeForMatch()}") {
            val found = deezerRetry.run("avatar $name") { musicBrainz().art.getArtistAvatar(name) }
            // «не нашлось» тоже ответ: запоминаем его, чтобы не спрашивать снова
            val result = if (found.exceptionOrNull() is MusicBrainzException.NotFoundException) Result.success(null) else found
            result.map { artist ->
                // Поиск Deezer отдаёт ближайшее имя, а не точное: чужое лицо хуже пустого места.
                // Но ヨルシカ там записана как Yorushika: имена в разных письменностях сравнить нельзя, верим поиску
                if (artist != null && (artist.name.normalizeForMatch() == name.normalizeForMatch() ||
                            artist.name.dominantScript() != name.dominantScript())
                ) {
                    artist.pictureXl ?: artist.pictureBig ?: artist.pictureMedium.orEmpty()
                } else ""
            }
        }.getOrNull()
        return url?.takeIf { it.isNotEmpty() }?.let { ImageData.Url(it) }
    }
}

private val LUCENE_SPECIAL = Regex("""([+\-!(){}\[\]^"~*?:\\/]|&&|\|\|)""")

private fun String.escapeLucene(): String = trim().replace(LUCENE_SPECIAL, """\\$1""")

private fun String.escapeQuotes(): String = replace("\\", "\\\\").replace("\"", "\\\"")
