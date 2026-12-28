package com.example.garden.repository.matching

import androidx.room.withTransaction
import com.example.garden.AniLibriaClient
import com.example.garden.MangaDexClient
import com.example.garden.database.AppDatabase
import com.example.garden.database.dao.ObjectDataDao
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.artistNames
import com.example.garden.musicplayer.artistRefs
import com.example.garden.musicplayer.format
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.repository.history.HistoryRepository
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.webObjects.WebObjectsUpdater
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.manualExternalId
import com.example.garden.utils.matching.LocalTrack
import com.example.garden.utils.matching.TrackMatch
import com.example.garden.utils.matching.allNames
import com.example.garden.utils.matching.durationsMatch
import com.example.garden.utils.matching.matchAlbum
import com.example.garden.utils.matching.matchArtist
import com.example.garden.utils.matching.matchTrack
import com.example.garden.utils.matching.matchesAny
import com.example.garden.utils.matching.matchesArtists
import com.example.garden.utils.toMusicCard
import com.github.wirye.musicBrainzkt.model.Artist
import com.github.wirye.musicBrainzkt.model.Recording
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/** Сколько треков альбома или артиста проверять запросами: дальше хватает уже полученных данных. */
private const val MAX_PROBES = 5
private const val MAX_ALBUM_CANDIDATES = 3
private const val COVER_ART_HOST = "https://coverartarchive.org/"

class MatchingRepositoryImpl(
    private val db: AppDatabase,
    private val dao: ObjectDataDao,
    private val musicWebRepository: MusicWebRepository,
    private val historyRepository: HistoryRepository,
    private val updater: WebObjectsUpdater
) : MatchingRepository {

    private val locks = ConcurrentHashMap<Long, Mutex>()

    override suspend fun match(localId: Long): String? = locks.getOrPut(localId) { Mutex() }.withLock {
        val entity = dao.getRawObjectById(localId) ?: return@withLock null
        val card = entity.info as? ObjectData.Card ?: return@withLock null
        entity.externalId?.let { return@withLock it }
        if (card.name.isBlank() || card.manualExternalId != null) return@withLock null

        when (card) {
            is ObjectData.Card.Music -> findTrack(entity, card)
            is ObjectData.Card.Album -> findAlbum(entity, card)
            is ObjectData.Card.Artist -> if (card.artistType == ArtistType.Music) findArtist(entity, card) else null
            is ObjectData.Card.Anime -> findAnime(entity, card)
            is ObjectData.Card.Manga -> findManga(entity, card)
            is ObjectData.Card.Playlist -> null
        }
        dao.getRawObjectById(localId)?.externalId
    }

    // ───────────────────────────── трек ─────────────────────────────

    private suspend fun findTrack(entity: ObjectEntity, card: ObjectData.Card.Music): TrackMatch {
        val refs = card.artistRefs()
        if (refs.isEmpty()) return TrackMatch.None
        val local = card.toLocalTrack(albumsOf(entity.id))

        val mbid = refs.firstNotNullOfOrNull { it.musicBrainzId }
            ?: refs.firstNotNullOfOrNull { ref -> localArtist(ref.name)?.externalId }
        var match = matchTrack(local, findRecordings(card.name, refs.first().name, mbid), entity.dontMatchExternalIds)
        if (match is TrackMatch.None) {
            // имя могло быть записано иначе (なとり / natori): ищем по названию, а имя сверяем с алиасами
            match = matchTrack(local, findRecordings(card.name, artistName = null, artistMbid = null), entity.dontMatchExternalIds)
        }
        if (match is TrackMatch.Exact) saveTrack(entity.id, match.recording)
        return match
    }

    private suspend fun findRecordings(name: String, artistName: String?, artistMbid: String?): List<Recording> =
        musicWebRepository.findRecordings(name, artistName, artistMbid).getOrNull().orEmpty()

    private fun ObjectData.Card.Music.toLocalTrack(albums: List<String> = emptyList()) =
        LocalTrack(name = name, artists = artistNames(), durationMs = durationMs, albums = albums)

    private suspend fun albumsOf(trackId: Long): List<String> =
        dao.getOriginalsByElementType(ElementType.AlbumCard)
            .filter { (it.info as? ObjectData.Card.Album)?.songs?.contains(trackId) == true }
            .map { it.name }

    private suspend fun saveTrack(localId: Long, recording: Recording) {
        val web = recording.toMusicCard()
        saveTrack(localId, web, recording.artistCredit.orEmpty().map { it.artist })
    }

    /** Записать связь трека и дополнить пустые поля: авторов, обложку, длительность, жанры */
    private suspend fun saveTrack(localId: Long, web: ObjectData.Card.Music, credits: List<Artist>) {
        val externalId = web.externalId ?: return
        val saved = save<ObjectData.Card.Music>(localId, externalId) { card ->
            card.copy(
                authors = card.authors.withArtistIds(web.artistRefs(), credits),
                image = if (card.image.isNull()) web.image else card.image,
                durationMs = card.durationMs?.takeIf { it > 0 } ?: web.durationMs,
                genre = card.genre.ifEmpty { web.genre }
            )
        }
        if (saved == null) return

        // Имя совпало, и есть трек с той же длительностью: этого достаточно, чтобы связать и артиста
        if (durationsMatch(saved.durationMs, web.durationMs)) {
            saved.artistRefs().forEach { ref ->
                val artist = ref.musicBrainzId?.let { localArtist(ref.name) } ?: return@forEach
                if (artist.externalId == null && ref.musicBrainzId !in artist.dontMatchExternalIds) {
                    save<ObjectData.Card.Artist>(artist.id, ref.musicBrainzId) { it }
                }
            }
        }
    }

    /** Дописать авторам MBID. Имена, которые указал пользователь, не меняются */
    private fun List<String>.withArtistIds(web: List<ArtistRef>, credits: List<Artist>): List<String> =
        map { raw ->
            val ref = parseArtistRef(raw)
            if (ref.musicBrainzId != null) return@map raw
            val id = credits.firstOrNull { ref.name.matchesAny(it.allNames()) }?.id
                ?: web.firstOrNull { ref.name.matchesAny(listOf(it.name)) }?.musicBrainzId
            ArtistRef(ref.name, id).format()
        }

    private suspend fun localArtist(name: String): ObjectEntity? =
        dao.getOriginalsByName(name, ElementType.ArtistCard)
            .firstOrNull { (it.info as? ObjectData.Card.Artist)?.artistType == ArtistType.Music }

    // ───────────────────────────── альбом ─────────────────────────────

    private suspend fun findAlbum(entity: ObjectEntity, card: ObjectData.Card.Album) {
        val tracks = dao.getByIds(card.songs).filter { it.info is ObjectData.Card.Music }
        if (tracks.isEmpty()) return
        val artists = card.artistNames().ifEmpty {
            tracks.flatMap { (it.info as ObjectData.Card.Music).artistNames() }.distinct()
        }
        val localTracks = tracks.map { (it.info as ObjectData.Card.Music).toLocalTrack(listOf(card.name)) }

        // Сначала треки: в найденной записи уже перечислены альбомы, на которых она вышла
        val fromTracks = tracks.take(MAX_PROBES).firstNotNullOfOrNull { track ->
            val recording = findOrLoadRecording(track) ?: return@firstNotNullOfOrNull null
            recording.releases.orEmpty().mapNotNull { it.releaseGroup }
                .firstOrNull { it.id !in entity.dontMatchExternalIds && card.name.matchesAny(listOf(it.title)) }
                ?.id
                ?.takeIf { recording.artistCredit.matchesArtists(artists) }
        }

        val albumId = fromTracks ?: musicWebRepository.findReleaseGroups(card.name, artists.firstOrNull())
            .getOrNull().orEmpty()
            .filter { it.id !in entity.dontMatchExternalIds }
            .take(MAX_ALBUM_CANDIDATES)
            .firstOrNull { group ->
                val webTracks = musicWebRepository.getAlbum(group.id).getOrNull()?.tracks.orEmpty().map { it.name }
                matchAlbum(card.name, artists, localTracks, group, webTracks, entity.dontMatchExternalIds)
            }?.id ?: return

        val web = musicWebRepository.getAlbum(albumId).getOrNull()
        save<ObjectData.Card.Album>(entity.id, albumId) { album ->
            album.copy(
                image = if (album.image.isNull() && web != null) web.album.image else album.image,
                albumType = album.albumType ?: web?.album?.albumType,
                year = album.year ?: web?.album?.year
            )
        }

        // Состав альбома известен: остальные треки связываются без отдельных запросов
        web?.tracks?.forEach { webTrack ->
            val local = dao.getByIds(card.songs).firstOrNull { track ->
                val music = track.info as? ObjectData.Card.Music
                track.externalId == null && music != null && music.manualExternalId == null &&
                        webTrack.externalId !in track.dontMatchExternalIds &&
                        music.name.matchesAny(listOf(webTrack.name)) &&
                        // альбом общий, поэтому неизвестная длительность не мешает
                        (music.durationMs.isUnknown() || webTrack.durationMs.isUnknown() ||
                                durationsMatch(music.durationMs, webTrack.durationMs))
            } ?: return@forEach
            saveTrack(local.id, webTrack, credits = emptyList())
        }
    }

    private fun Long?.isUnknown(): Boolean = this == null || this <= 0L

    private suspend fun findOrLoadRecording(track: ObjectEntity): Recording? {
        track.externalId?.let { return musicWebRepository.getRecording(it).getOrNull() }
        val card = track.info as? ObjectData.Card.Music ?: return null
        return (findTrack(track, card) as? TrackMatch.Exact)?.recording
    }

    // ───────────────────────────── артист ─────────────────────────────

    private suspend fun findArtist(entity: ObjectEntity, card: ObjectData.Card.Artist) {
        val tracks = dao.getOriginalsMentioning(card.name, null, ElementType.MusicCard)
            .filter { track -> (track.info as? ObjectData.Card)?.artistNames().orEmpty().any { it.matchesAny(listOf(card.name)) } }
            .take(MAX_PROBES)
        if (tracks.isEmpty()) return

        // Точное совпадение любого трека само запишет артиста (см. saveTrack)
        val candidates = LinkedHashMap<String, Pair<Artist, MutableList<Recording>>>()
        tracks.forEach { track ->
            val music = track.info as ObjectData.Card.Music
            findTrack(track, music)
            if (dao.getRawObjectById(entity.id)?.externalId != null) return
            findRecordings(music.name, card.name, artistMbid = null).forEach { recording ->
                recording.artistCredit.orEmpty().forEach { credit ->
                    candidates.getOrPut(credit.artist.id) { credit.artist to mutableListOf() }.second += recording
                }
            }
        }

        val localTracks = tracks.map { (it.info as ObjectData.Card.Music).toLocalTrack() }
        candidates.values
            .filter { (artist, recordings) ->
                matchArtist(card.name, localTracks, artist, recordings, entity.dontMatchExternalIds)
            }
            .maxByOrNull { (_, recordings) -> recordings.size }
            ?.let { (artist, _) -> save<ObjectData.Card.Artist>(entity.id, artist.id) { it } }
    }

    // ───────────────────────────── аниме и манга ─────────────────────────────

    /** Для аниме и манги длительностей и треков нет: берём только единственное точное совпадение названия */
    private suspend fun findAnime(entity: ObjectEntity, card: ObjectData.Card.Anime) {
        val found = AniLibriaClient.search.search(card.name, 15).also { currentCoroutineContext().ensureActive() }
            .getOrNull().orEmpty()
            .filter { title ->
                title.id.toString() !in entity.dontMatchExternalIds &&
                        card.name.matchesAny(listOf(title.name?.russian, title.name?.english, title.name?.alternative))
            }
        val title = found.singleOrNull() ?: return
        save<ObjectData.Card.Anime>(entity.id, title.id.toString()) { it }
    }

    private suspend fun findManga(entity: ObjectEntity, card: ObjectData.Card.Manga) {
        val found = MangaDexClient.manga.searchManga(title = card.name, limit = 15)
            .also { currentCoroutineContext().ensureActive() }
            .getOrNull()?.items.orEmpty()
            .filter { manga ->
                val titles = manga.attributes.title.values.values +
                        manga.attributes.altTitles.flatMap { it.values.values }
                manga.id !in entity.dontMatchExternalIds && card.name.matchesAny(titles)
            }
        val manga = found.singleOrNull() ?: return
        save<ObjectData.Card.Manga>(entity.id, manga.id) { it }
    }

    // ───────────────────────────── запись ─────────────────────────────

    /**
     * Строка перечитывается внутри транзакции: пока шли запросы, карточку могли изменить, связать вручную или удалить.
     */
    private suspend inline fun <reified T : ObjectData.Card> save(
        localId: Long,
        externalId: String,
        crossinline transform: (T) -> ObjectData.Card
    ): T? {
        val saved = db.withTransaction {
            val entity = dao.getRawObjectById(localId) ?: return@withTransaction null
            val card = entity.info as? T ?: return@withTransaction null
            if (entity.externalId != null || card.manualExternalId != null || externalId in entity.dontMatchExternalIds) {
                return@withTransaction null
            }
            val changed = transform(card)
            dao.justUpsertObject(entity.copy(externalId = externalId, info = changed))
            changed to entity.elementType
        } ?: return null
        updater.linkLocal(externalId, saved.second, localId)
        historyRepository.onLinked(localId, externalId)
        return saved.first as? T
    }

    override suspend fun rejectMatch(localId: Long) {
        val rejected = db.withTransaction {
            val entity = dao.getRawObjectById(localId) ?: return@withTransaction null
            val card = entity.info as? ObjectData.Card ?: return@withTransaction null
            val externalId = entity.externalId ?: return@withTransaction null
            if (card.manualExternalId != null) return@withTransaction null
            dao.justUpsertObject(
                entity.copy(
                    externalId = null,
                    dontMatchExternalIds = (entity.dontMatchExternalIds + externalId).distinct(),
                    info = card.withoutWebCover()
                )
            )
            externalId
        } ?: return
        updater.unlinkLocal(localId, rejected)
        historyRepository.onLinked(localId, null)
        match(localId)
    }

    /** Обложка пришла вместе с неверной связью */
    private fun ObjectData.Card.withoutWebCover(): ObjectData.Card {
        val url = (image as? ImageData.Url)?.url ?: return this
        if (!url.startsWith(COVER_ART_HOST)) return this
        return when (this) {
            is ObjectData.Card.Music -> copy(image = ImageData.Url(""))
            is ObjectData.Card.Album -> copy(image = ImageData.Url(""))
            else -> this
        }
    }
}
