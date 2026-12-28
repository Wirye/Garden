package com.example.garden.repository.music

import android.util.LruCache
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.utils.UserMessages
import com.example.garden.utils.albumCoverUrl
import com.example.garden.utils.earliestOfficial
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.musicVideoRecordingId
import com.example.garden.utils.toAlbumCard
import com.example.garden.utils.toArtistRefs
import com.example.garden.utils.toMusicCard
import com.example.garden.utils.toObjectEntity
import com.example.garden.utils.youTubeUrl
import com.github.wirye.listenBrainzkt.ListenBrainzClient
import com.github.wirye.listenBrainzkt.exception.ListenBrainzException
import com.github.wirye.listenBrainzkt.model.RadioArtist
import com.github.wirye.listenBrainzkt.model.TagRadioRecording
import com.github.wirye.listenBrainzkt.model.TopRecording
import com.github.wirye.listenBrainzkt.model.TopReleaseGroup
import com.github.wirye.listenBrainzkt.model.coverArtUrl
import com.github.wirye.musicBrainzkt.MusicBrainzClient
import com.github.wirye.musicBrainzkt.model.Artist
import com.github.wirye.musicBrainzkt.model.ArtistInclude
import com.github.wirye.musicBrainzkt.model.Recording
import com.github.wirye.musicBrainzkt.model.RecordingInclude
import com.github.wirye.musicBrainzkt.model.RelationInclude
import com.github.wirye.musicBrainzkt.model.ReleaseGroup
import com.github.wirye.musicBrainzkt.model.ReleaseGroupInclude
import com.github.wirye.musicBrainzkt.model.ReleaseInclude
import com.github.wirye.musicBrainzkt.model.SearchResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

private const val CACHE_SIZE = 300
private const val PAGE_SIZE = 100

class MusicWebRepositoryImpl(
    private val musicBrainz: () -> MusicBrainzClient,
    private val listenBrainz: () -> ListenBrainzClient,
    private val messages: UserMessages
) : MusicWebRepository {

    private val cache = LruCache<String, Any>(CACHE_SIZE)
    private val locks = ConcurrentHashMap<String, Mutex>()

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
            musicBrainz().search
                .searchRecordingsByQuery("recording:($text)^2 OR artist:($text)", limit)
                .map { it.items.mapIndexed { index, recording -> recording.toObjectEntity(index) } }
        }
    }

    override suspend fun searchAlbums(query: String, limit: Int): Result<List<ObjectEntity>> {
        val text = query.escapeLucene()
        return cached("searchAlbums:$query:$limit") {
            musicBrainz().search
                .searchReleaseGroups("releasegroup:($text)^2 OR artist:($text)", limit)
                .map { it.items.mapIndexed { index, group -> group.toObjectEntity(index) } }
        }
    }

    override suspend fun searchArtists(query: String, limit: Int): Result<List<ObjectEntity>> {
        val text = query.escapeLucene()
        return cached("searchArtists:$query:$limit") {
            musicBrainz().search
                .searchArtists("artist:($text) OR alias:($text)", limit)
                .map { it.items.mapIndexed { index, artist -> artist.toObjectEntity(index) } }
        }
    }

    override suspend fun findRecordings(
        name: String,
        artistName: String?,
        artistMbid: String?
    ): Result<List<Recording>> = cached("findRecordings:$name:$artistName:$artistMbid") {
        musicBrainz().search.searchRecordings(
            title = name,
            artist = artistName.takeIf { artistMbid == null },
            limit = 25,
            artistMbid = artistMbid
        ).map { it.items }
    }

    override suspend fun findReleaseGroups(name: String, artistName: String?): Result<List<ReleaseGroup>> =
        cached("findReleaseGroups:$name:$artistName") {
            val artist = artistName?.let { " AND artist:\"${it.escapeQuotes()}\"" }.orEmpty()
            musicBrainz().search
                .searchReleaseGroups("releasegroup:\"${name.escapeQuotes()}\"$artist", 10)
                .map { it.items }
        }

    override suspend fun getRecording(mbid: String): Result<Recording> = cached("recording:$mbid") {
        musicBrainz().lookup.getRecording(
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

    override suspend fun getArtist(mbid: String): Result<Artist> = cached("artist:$mbid") {
        musicBrainz().lookup.getArtist(
            mbid = mbid,
            include = setOf(ArtistInclude.ALIASES, ArtistInclude.GENRES)
        )
    }

    override suspend fun getAlbum(mbid: String): Result<WebAlbum> = cached("album:$mbid") {
        runCatching {
            val group = musicBrainz().lookup.getReleaseGroup(
                mbid = mbid,
                include = setOf(ReleaseGroupInclude.RELEASES, ReleaseGroupInclude.ARTIST_CREDITS)
            ).getOrThrow()
            // в lookup приходит не больше 25 изданий; если их больше, нужное ищем через browse
            val releases = group.releases.orEmpty().let { included ->
                if (included.size < 25) included
                else musicBrainz().browse.getReleasesByReleaseGroup(mbid, limit = PAGE_SIZE).getOrNull()?.items ?: included
            }
            val album = group.toAlbumCard()
            val release = releases.earliestOfficial()?.let {
                musicBrainz().lookup.getRelease(
                    mbid = it.id,
                    include = setOf(
                        ReleaseInclude.RECORDINGS,
                        ReleaseInclude.ARTIST_CREDITS,
                        ReleaseInclude.RECORDING_LEVEL_RELS,
                        ReleaseInclude.URL_RELS
                    )
                ).getOrThrow()
            }
            val tracks = release?.media.orEmpty().flatMap { it.allTracks.orEmpty() }
                .mapNotNull { track ->
                    val recording = track.recording ?: return@mapNotNull null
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
            musicBrainz().browse.getRecordingsByArtist(
                artistMbid = mbid,
                include = setOf(RecordingInclude.ARTIST_CREDITS, RecordingInclude.GENRES),
                limit = PAGE_SIZE,
                offset = offset,
                relations = setOf(RelationInclude.URL_RELS)
            )
        }

    override suspend fun getArtistReleaseGroups(mbid: String, offset: Int): Result<SearchResult<ReleaseGroup>> =
        cached("artistReleaseGroups:$mbid:$offset") {
            musicBrainz().browse.getReleaseGroupsByArtist(
                artistMbid = mbid,
                include = setOf(ReleaseGroupInclude.ARTIST_CREDITS),
                type = "album|ep|single",
                limit = PAGE_SIZE,
                offset = offset
            )
        }

    override suspend fun getTopRecordings(artistMbid: String): Result<List<TopRecording>> =
        cachedListenBrainz("topRecordings:$artistMbid") {
            listenBrainz().popularity.getTopRecordingsForArtist(artistMbid)
        }

    override suspend fun getTopReleaseGroups(artistMbid: String): Result<List<TopReleaseGroup>> =
        cachedListenBrainz("topReleaseGroups:$artistMbid") {
            listenBrainz().popularity.getTopReleaseGroupsForArtist(artistMbid)
        }

    override suspend fun getArtistRadio(artistMbid: String): Result<List<RadioArtist>> =
        cachedListenBrainz("artistRadio:$artistMbid") {
            listenBrainz().radio.getArtistRadio(artistMbid, maxSimilarArtists = 15, maxRecordingsPerArtist = 20)
        }

    // не кешируется: каждый запрос даёт новую случайную подборку
    override suspend fun getTagsRadio(tags: List<String>): Result<List<TagRadioRecording>> =
        listenBrainz().radio.getTagsRadio(tags, count = 50).onFailure {
            if (it is ListenBrainzException.UnauthorizedException) messages.listenBrainzTokenNeeded()
        }

    override suspend fun getRecordingCovers(recordingMbids: List<String>): Map<String, ImageData> =
        recordingMbids.distinct().chunked(50).flatMap { chunk ->
            listenBrainz().metadata.getRecordings(chunk).getOrNull().orEmpty().mapNotNull { (mbid, metadata) ->
                val release = metadata.release ?: return@mapNotNull null
                val url = coverArtUrl(release.caaReleaseMbid, release.caaId)
                    ?: release.releaseGroupMbid?.let { albumCoverUrl(it) }
                    ?: return@mapNotNull null
                mbid to ImageData.Url(url)
            }
        }.toMap()

    override suspend fun findYouTubeUrl(recordingMbid: String): Result<String?> {
        val recording = getRecording(recordingMbid).getOrElse { return Result.failure(it) }
        recording.relations.youTubeUrl()?.let { return Result.success(it) }
        val videoId = recording.relations.musicVideoRecordingId() ?: return Result.success(null)
        return getRecording(videoId).map { it.relations.youTubeUrl() }
    }

    override suspend fun getArtistAvatar(name: String): ImageData? {
        if (name.isBlank()) return null
        val url = cached("avatar:${name.normalizeForMatch()}") {
            musicBrainz().art.getArtistAvatar(name).map { artist ->
                // поиск Deezer отдаёт ближайшее имя, а не точное: чужое лицо хуже пустого места
                if (artist != null && artist.name.normalizeForMatch() == name.normalizeForMatch()) {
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
