package com.example.garden.viewmodel

import android.os.Parcelable
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.CarouselType
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.TrackLinkEntity
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.artistRefs
import com.example.garden.repository.avatars.ArtistAvatarRepository
import com.example.garden.repository.matching.MatchingRepository
import com.example.garden.repository.music.MUSIC_LOG_TAG
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.trackLinks.TrackLinkRepository
import com.example.garden.repository.webObjects.WebObjectsRepository
import com.example.garden.ui.utils.availableCardTypes
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.isLinkUnknown
import com.example.garden.utils.isLocalId
import com.example.garden.utils.isSingleOrEp
import com.example.garden.utils.isWebId
import com.example.garden.utils.matching.matchesAny
import com.example.garden.utils.matching.matchesArtists
import com.example.garden.utils.matching.mergeLocalAndWeb
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.matching.substituteLocal
import com.example.garden.utils.toAlbumCard
import com.example.garden.utils.toLongId
import com.example.garden.utils.toMusicCard
import com.example.garden.utils.webArtistCard
import com.example.garden.utils.withKnownLink
import com.example.garden.viewmodel.utils.ArtistPagingSource
import com.example.garden.viewmodel.utils.WebPage
import com.github.wirye.musicBrainzkt.model.Recording
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.parcelize.Parcelize
import androidx.paging.map

/** Для скольких треков альбома искать ссылку: на каждый уходит запрос к MusicBrainz */
private const val MAX_UNKNOWN_LINKS = 30

/** Что показывает страница «Смотреть все». */
@Parcelize
sealed interface WatchAllSource : Parcelable {
    @Parcelize
    data class Carousel(
        val id: Long,
        val carouselType: CarouselType,
        val collectionType: CollectionType
    ) : WatchAllSource

    @Parcelize
    data class ArtistTracks(val name: String, val mbid: String?) : WatchAllSource

    @Parcelize
    data class ArtistAlbums(val name: String, val mbid: String?, val singles: Boolean) : WatchAllSource
}

/** Общее для страниц, которые дополняются из сети */
interface WebPageState {
    val isLoading: Boolean

    /** Сеть не ответила даже после повторов: показано только то, что есть локально */
    val isFailed: Boolean
}

data class ArtistPageState(
    val image: ImageData? = null,
    /** Известен, если артиста удалось сопоставить */
    val mbid: String? = null,
    val tracks: List<ObjectData.Card.Music> = emptyList(),
    val albums: List<ObjectData.Card.Album> = emptyList(),
    val singles: List<ObjectData.Card.Album> = emptyList(),
    override val isLoading: Boolean = true,
    override val isFailed: Boolean = false
) : WebPageState

data class AlbumPageState(
    val album: ObjectData.Card.Album,
    /** Локальная карточка артиста, если она есть: её имя и картинка главнее */
    val artist: ObjectData.Card.Artist? = null,
    val tracks: List<ObjectData.Card.Music> = emptyList(),
    override val isLoading: Boolean = true,
    override val isFailed: Boolean = false
) : WebPageState

data class PlaylistPageState(
    val cards: List<ObjectData.Card> = emptyList(),
    val isLoading: Boolean = true
)

/** Страницы артиста, альбома, плейлиста и «Смотреть все». Локальное приходит сразу, веб следом; в БД списки не пишутся. */
class MusicPagesViewModel(
    private val objectRepository: ObjectRepository,
    private val webObjectsRepository: WebObjectsRepository,
    private val musicWebRepository: MusicWebRepository,
    private val matchingRepository: MatchingRepository,
    private val trackLinks: TrackLinkRepository,
    private val artistAvatars: ArtistAvatarRepository
) : ViewModel() {

    /** Ссылки, найденные и указанные отдельно от карточек: страницы показывают треки вместе с ними */
    val links: StateFlow<Map<String, TrackLinkEntity>> = trackLinks.links

    /** У части треков альбома ссылка лежит в записи-клипе. Найденное попадёт в [links] */
    suspend fun findUnknownLinks(tracks: List<ObjectData.Card.Music>) =
        tracks.filter { it.id.isWebId() && it.isLinkUnknown }.take(MAX_UNKNOWN_LINKS)
            .forEach { track -> track.externalId?.let { trackLinks.find(it) } }

    suspend fun getArtistAvatar(name: String): ImageData? = musicWebRepository.getArtistAvatar(name)

    // ───────────────────────────── артист ─────────────────────────────

    /** @param refresh запросить всё заново, а не брать запомненные ответы */
    fun getArtistPage(card: ObjectData.Card.Artist, refresh: Boolean = false): Flow<ArtistPageState> = flow {
        if (refresh) musicWebRepository.forget(card.name)
        val ref = ArtistRef(card.name, card.externalId)
        val localTracks = objectRepository.getCardsByArtist(ref, ElementType.MusicCard)
            .filterIsInstance<ObjectData.Card.Music>()
        val localAlbums = objectRepository.getCardsByArtist(ref, ElementType.AlbumCard)
            .filterIsInstance<ObjectData.Card.Album>()

        fun albumImage(albums: List<ObjectData.Card.Album>): ImageData? =
            albums.filter { !it.image.isNull() }.maxByOrNull { it.year ?: 0 }?.image

        var state = ArtistPageState(
            image = card.image.takeIf { !it.isNull() } ?: albumImage(localAlbums),
            mbid = card.externalId,
            tracks = localTracks,
            albums = localAlbums.filter { !it.isSingleOrEp },
            singles = localAlbums.filter { it.isSingleOrEp }
        )
        emit(state)

        if (card.image.isNull()) {
            val known = card.externalId?.let { artistAvatars.getKnown(it) }
            (known ?: musicWebRepository.getArtistAvatar(card.name))?.let {
                state = state.copy(image = it)
                emit(state)
            }
        }

        val found = findArtistMbid(card)
        val mbid = found.getOrNull()
        Log.d(MUSIC_LOG_TAG, "Страница артиста «${card.name}»: mbid=$mbid, ошибка=${found.exceptionOrNull()}")
        if (mbid == null) {
            emit(state.copy(isLoading = false, isFailed = found.isFailure))
            return@flow
        }
        if (refresh) musicWebRepository.forget(mbid)
        state = state.copy(mbid = mbid)

        coroutineScope {
            val webTracks = async { getArtistTracks(mbid) }
            val webAlbums = async { getArtistAlbums(mbid) }

            val tracks = webTracks.await()
            state = state.copy(tracks = substituteLocal(localTracks, tracks.getOrNull().orEmpty()))
            emit(state)

            val foundAlbums = webAlbums.await()
            Log.d(
                MUSIC_LOG_TAG,
                "Страница артиста «${card.name}»: треков ${tracks.getOrNull()?.size}, альбомов ${foundAlbums.getOrNull()?.size}"
            )
            val albums = substituteLocal(localAlbums, foundAlbums.getOrNull().orEmpty())
            state = state.copy(
                albums = albums.filter { !it.isSingleOrEp },
                singles = albums.filter { it.isSingleOrEp },
                image = state.image ?: albumImage(albums),
                isLoading = false,
                isFailed = tracks.isFailure || foundAlbums.isFailure
            )
            emit(state)
        }

        // в первый раз yt-dlp отвечает несколько секунд: до этого на странице аватарка из Deezer
        if (card.image.isNull()) artistAvatars.find(mbid)?.let { emit(state.copy(image = it)) }
    }

    /**
     * Карточка могла не сопоставиться: например, у неё нет ни одного локального трека, а без него нельзя сказать наверняка,
     * тот ли это артист. Для показа страницы хватает и имени, но сама карточка с найденным артистом не связывается.
     */
    private suspend fun findArtistMbid(card: ObjectData.Card.Artist): Result<String?> {
        card.externalId?.let { return Result.success(it) }
        if (card.artistType != ArtistType.Music) return Result.success(null)
        val localId = card.id.takeIf { it.isLocalId() }?.toLongId()
        localId?.let { matchingRepository.match(it) }?.let { return Result.success(it) }
        val rejected = localId?.let { objectRepository.getRawById(it) }?.dontMatchExternalIds.orEmpty()
        return musicWebRepository.findArtistMbid(card.name, except = rejected)
    }

    /** По популярности из ListenBrainz, а без неё новые первыми. Ссылки на YouTube берутся из первых 100 записей. */
    private suspend fun getArtistTracks(mbid: String): Result<List<ObjectData.Card.Music>> = coroutineScope {
        val topRequest = async { musicWebRepository.getTopRecordings(mbid) }
        val response = musicWebRepository.getArtistRecordings(mbid)
        val page = response.getOrNull()
        val recordings = page?.items.orEmpty()
        val byId = recordings.associateBy { it.id }
        // записей не больше страницы: значит, ссылки проверены у всех
        val isComplete = page != null && page.total <= recordings.size

        val top = topRequest.await().getOrNull().orEmpty()
        if (top.isNotEmpty()) {
            val artists = musicWebRepository.getRecordingArtists(
                top.filter { it.artistMbids.size != 1 && it.recordingMbid !in byId }.map { it.recordingMbid }
            )
            return@coroutineScope Result.success(top.mapIndexed { index, recording ->
                val card = recording.toMusicCard(index, artists[recording.recordingMbid])
                val found = byId[recording.recordingMbid]?.toMusicCard(index, linksLoaded = true)
                card.copy(
                    song = found?.song,
                    isLinkChecked = found?.isLinkChecked ?: isComplete,
                    authors = found?.authors?.ifEmpty { null } ?: card.authors,
                    genre = found?.genre.orEmpty()
                )
            })
        }
        response.onFailure { return@coroutineScope Result.failure(it) }
        // одну песню издают много раз: в списке по дате нужна только последняя запись
        val latest = recordings.newestFirst().distinctBy { it.title.orEmpty().normalizeForMatch() }
        val covers = musicWebRepository.getRecordingCovers(latest.map { it.id })
        Result.success(latest.mapIndexed { index, recording ->
            val card = recording.toMusicCard(index, linksLoaded = true)
            card.copy(image = covers[recording.id] ?: card.image)
        })
    }

    private suspend fun getArtistAlbums(mbid: String): Result<List<ObjectData.Card.Album>> {
        val top = musicWebRepository.getTopReleaseGroups(mbid).getOrNull().orEmpty()
            .mapIndexed { index, group -> group.toAlbumCard(index) }
        val response = musicWebRepository.getArtistReleaseGroups(mbid)
        if (top.isEmpty()) response.onFailure { return Result.failure(it) }
        val rest = response.getOrNull()?.items.orEmpty()
            .sortedByDescending { it.firstReleaseDate.orEmpty() }
            .mapIndexed { index, group -> group.toAlbumCard(top.size + index) }
        return Result.success(mergeLocalAndWeb(top, rest))
    }

    private fun List<Recording>.newestFirst(): List<Recording> =
        filter { it.video != true }.sortedByDescending { it.firstReleaseDate.orEmpty() }

    // ───────────────────────────── альбом ─────────────────────────────

    /** @param refresh запросить всё заново, а не брать запомненные ответы */
    fun getAlbumPage(card: ObjectData.Card.Album, refresh: Boolean = false): Flow<AlbumPageState> = flow {
        if (refresh) musicWebRepository.forget(card.name)
        val localTracks = objectRepository.getCardsByIds(card.songs).filterIsInstance<ObjectData.Card.Music>()
        val artistRef = (card.artistRefs() + localTracks.flatMap { it.artistRefs() }).firstOrNull()
        var state = AlbumPageState(
            album = card,
            artist = artistRef?.let { objectRepository.findArtist(it) ?: webArtistCard(it.musicBrainzId, it.name) },
            tracks = localTracks
        )
        emit(state)

        val externalId = findAlbumMbid(card, artistRef?.name)
        if (refresh) externalId.getOrNull()?.let { musicWebRepository.forget(it) }
        val response = externalId.getOrNull()?.let { musicWebRepository.getAlbum(it) }
        val web = response?.getOrNull()
        val isFailed = externalId.isFailure || response?.isFailure == true
        Log.d(
            MUSIC_LOG_TAG,
            "Страница альбома «${card.name}»: mbid=${externalId.getOrNull()}, треков ${web?.tracks?.size}, " +
                    "ошибка=${externalId.exceptionOrNull() ?: response?.exceptionOrNull()}"
        )
        if (web != null) {
            // после сопоставления у локальных треков появились id: перечитываем их
            val linkedTracks = objectRepository.getCardsByIds(card.songs).filterIsInstance<ObjectData.Card.Music>()
            val ownVersions = objectRepository
                .getByExternalIds(web.tracks.mapNotNull { it.externalId }, ElementType.MusicCard)
                .mapNotNull { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card.Music }
            val webTracks = web.tracks.map { track -> ownVersions.firstOrNull { it.externalId == track.externalId } ?: track }

            state = state.copy(
                album = card.copy(
                    image = if (card.image.isNull()) web.album.image else card.image,
                    albumType = card.albumType ?: web.album.albumType,
                    year = card.year ?: web.album.year,
                    author = card.author.ifBlank { web.album.author },
                    authors = card.authors.ifEmpty { if (card.author.isBlank()) web.album.authors else emptyList() }
                ),
                tracks = substituteLocal(linkedTracks, webTracks)
            )
            if (state.artist == null) {
                val ref = web.album.artistRefs().firstOrNull()
                state = state.copy(
                    artist = ref?.let { objectRepository.findArtist(it) ?: webArtistCard(it.musicBrainzId, it.name) }
                )
            }
            emit(state)
        }

        state.artist?.takeIf { it.image.isNull() }?.let { artist ->
            val known = artist.externalId?.let { artistAvatars.getKnown(it) }
            (known ?: musicWebRepository.getArtistAvatar(artist.name))?.let {
                state = state.copy(artist = artist.copy(image = it))
            }
        }
        emit(state.copy(isLoading = false, isFailed = isFailed))
    }

    /** Как и у артиста: если карточка не сопоставилась, для показа хватает названия вместе с исполнителем. */
    private suspend fun findAlbumMbid(card: ObjectData.Card.Album, artistName: String?): Result<String?> {
        card.externalId?.let { return Result.success(it) }
        val localId = card.id.takeIf { it.isLocalId() }?.toLongId()
        localId?.let { matchingRepository.match(it) }?.let { return Result.success(it) }
        if (artistName.isNullOrBlank()) return Result.success(null)
        val rejected = localId?.let { objectRepository.getRawById(it) }?.dontMatchExternalIds.orEmpty()
        return musicWebRepository.findReleaseGroups(card.name, artistName).map { groups ->
            groups.firstOrNull {
                it.id !in rejected && card.name.matchesAny(listOf(it.title)) &&
                        it.artistCredit.matchesArtists(listOf(artistName))
            }?.id
        }
    }

    // ───────────────────────────── плейлист ─────────────────────────────

    fun getPlaylistPage(card: ObjectData.Card.Playlist): Flow<PlaylistPageState> = flow {
        emit(PlaylistPageState(cards = objectRepository.getCardsByIds(card.cardsList), isLoading = false))
    }

    // ───────────────────────────── «Смотреть все» ─────────────────────────────

    private val watchAllFlows = HashMap<WatchAllSource, Flow<PagingData<ObjectData.Card>>>()

    /** Перед обновлением страницы: иначе вместо новых ответов придут запомненные */
    fun forgetWatchAll(source: WatchAllSource) {
        when (source) {
            is WatchAllSource.Carousel -> Unit
            is WatchAllSource.ArtistTracks -> source.mbid?.let { musicWebRepository.forget(it) }
            is WatchAllSource.ArtistAlbums -> source.mbid?.let { musicWebRepository.forget(it) }
        }
    }

    fun getWatchAll(source: WatchAllSource): Flow<PagingData<ObjectData.Card>> = watchAllFlows.getOrPut(source) {
        when (source) {
            is WatchAllSource.Carousel -> if (source.collectionType.isAddCardEnable) {
                objectRepository.getCarouselChildrenPaging(source.id)
            } else {
                webObjectsRepository.getCollectionPaging(
                    source.collectionType,
                    source.carouselType.availableCardTypes()
                )
            }

            is WatchAllSource.ArtistTracks -> webPager {
                ArtistPagingSource(
                    first = { getLocalAndTopTracks(source) },
                    next = { offset -> getMoreTracks(source.mbid, offset) }
                )
            }.cachedIn(viewModelScope).combine(links) { cards, links -> cards.map { it.withKnownLink(links) } }

            is WatchAllSource.ArtistAlbums -> webPager {
                ArtistPagingSource(
                    first = { getLocalAndTopAlbums(source) },
                    next = { offset -> getMoreAlbums(source, offset) }
                )
            }
        }.cachedIn(viewModelScope)
    }

    private fun webPager(source: () -> ArtistPagingSource): Flow<PagingData<ObjectData.Card>> = Pager(
        config = PagingConfig(pageSize = 100, enablePlaceholders = false, prefetchDistance = 10),
        pagingSourceFactory = source
    ).flow

    private suspend fun getLocalAndTopTracks(source: WatchAllSource.ArtistTracks): List<ObjectData.Card> {
        val local = objectRepository.getCardsByArtist(ArtistRef(source.name, source.mbid), ElementType.MusicCard)
            .filterIsInstance<ObjectData.Card.Music>()
        val web = source.mbid?.let { getArtistTracks(it) }
        // показать нечего, а сеть не ответила: пусть страница предложит повторить
        if (local.isEmpty()) web?.getOrThrow()
        return substituteLocal(local, web?.getOrNull().orEmpty())
    }

    private suspend fun getMoreTracks(mbid: String?, offset: Int): WebPage? {
        if (mbid == null) return null
        val page = musicWebRepository.getArtistRecordings(mbid, offset).getOrThrow()
        val covers = musicWebRepository.getRecordingCovers(page.items.map { it.id })
        val cards = page.items.filter { it.video != true }.map { recording ->
            val card = recording.toMusicCard(linksLoaded = true)
            card.copy(image = covers[recording.id] ?: card.image)
        }
        return WebPage(cards, nextOffset = (offset + page.items.size).takeIf { page.items.isNotEmpty() && it < page.total })
    }

    private suspend fun getLocalAndTopAlbums(source: WatchAllSource.ArtistAlbums): List<ObjectData.Card> {
        val local = objectRepository.getCardsByArtist(ArtistRef(source.name, source.mbid), ElementType.AlbumCard)
            .filterIsInstance<ObjectData.Card.Album>()
        val web = source.mbid?.let { getArtistAlbums(it) }
        if (local.isEmpty()) web?.getOrThrow()
        return substituteLocal(local, web?.getOrNull().orEmpty()).filter { it.isSingleOrEp == source.singles }
    }

    private suspend fun getMoreAlbums(source: WatchAllSource.ArtistAlbums, offset: Int): WebPage? {
        val mbid = source.mbid ?: return null
        val page = musicWebRepository.getArtistReleaseGroups(mbid, offset).getOrThrow()
        val cards = page.items.map { it.toAlbumCard() }.filter { it.isSingleOrEp == source.singles }
        return WebPage(cards, nextOffset = (offset + page.items.size).takeIf { page.items.isNotEmpty() && it < page.total })
    }
}
