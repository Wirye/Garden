package com.example.garden.viewmodel

import android.os.Parcelable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.garden.database.entities.CarouselType
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.artistRefs
import com.example.garden.repository.matching.MatchingRepository
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.webObjects.WebObjectsRepository
import com.example.garden.ui.utils.availableCardTypes
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.isLocalId
import com.example.garden.utils.isSingleOrEp
import com.example.garden.utils.matching.mergeLocalAndWeb
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.matching.substituteLocal
import com.example.garden.utils.toAlbumCard
import com.example.garden.utils.toLongId
import com.example.garden.utils.toMusicCard
import com.example.garden.utils.webArtistCard
import com.example.garden.viewmodel.utils.ArtistPagingSource
import com.example.garden.viewmodel.utils.WebPage
import com.github.wirye.musicBrainzkt.model.Recording
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.parcelize.Parcelize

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

data class ArtistPageState(
    val image: ImageData? = null,
    /** Известен, если артиста удалось сопоставить */
    val mbid: String? = null,
    val tracks: List<ObjectData.Card.Music> = emptyList(),
    val albums: List<ObjectData.Card.Album> = emptyList(),
    val singles: List<ObjectData.Card.Album> = emptyList(),
    val isLoading: Boolean = true
)

data class AlbumPageState(
    val album: ObjectData.Card.Album,
    /** Локальная карточка артиста, если она есть: её имя и картинка главнее */
    val artist: ObjectData.Card.Artist? = null,
    val tracks: List<ObjectData.Card.Music> = emptyList(),
    val isLoading: Boolean = true
)

data class PlaylistPageState(
    val cards: List<ObjectData.Card> = emptyList(),
    val isLoading: Boolean = true
)

/** Страницы артиста, альбома, плейлиста и «Смотреть все». Локальное приходит сразу, веб следом; в БД списки не пишутся. */
class MusicPagesViewModel(
    private val objectRepository: ObjectRepository,
    private val webObjectsRepository: WebObjectsRepository,
    private val musicWebRepository: MusicWebRepository,
    private val matchingRepository: MatchingRepository
) : ViewModel() {

    // ───────────────────────────── артист ─────────────────────────────

    fun getArtistPage(card: ObjectData.Card.Artist): Flow<ArtistPageState> = flow {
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
            musicWebRepository.getArtistAvatar(card.name)?.let {
                state = state.copy(image = it)
                emit(state)
            }
        }

        val mbid = card.externalId
            ?: card.id.takeIf { it.isLocalId() }?.let { matchingRepository.match(it.toLongId()) }
        if (mbid == null) {
            emit(state.copy(isLoading = false))
            return@flow
        }
        state = state.copy(mbid = mbid)

        coroutineScope {
            val webTracks = async { getArtistTracks(mbid) }
            val webAlbums = async { getArtistAlbums(mbid) }

            state = state.copy(tracks = substituteLocal(localTracks, webTracks.await()))
            emit(state)

            val albums = substituteLocal(localAlbums, webAlbums.await())
            state = state.copy(
                albums = albums.filter { !it.isSingleOrEp },
                singles = albums.filter { it.isSingleOrEp },
                image = state.image ?: albumImage(albums),
                isLoading = false
            )
            emit(state)
        }
    }

    /** По популярности из ListenBrainz, а без неё новые первыми. Ссылки на YouTube берутся из первых 100 записей. */
    private suspend fun getArtistTracks(mbid: String): List<ObjectData.Card.Music> {
        val page = musicWebRepository.getArtistRecordings(mbid).getOrNull()
        val recordings = page?.items.orEmpty()
        val byId = recordings.associateBy { it.id }
        // записей не больше страницы: значит, ссылки проверены у всех
        val isComplete = page != null && page.total <= recordings.size

        val top = musicWebRepository.getTopRecordings(mbid).getOrNull().orEmpty()
        if (top.isNotEmpty()) {
            return top.mapIndexed { index, recording ->
                val card = recording.toMusicCard(index)
                val found = byId[recording.recordingMbid]?.toMusicCard(index, linksLoaded = true)
                card.copy(
                    song = found?.song,
                    isLinkChecked = found != null || isComplete,
                    authors = found?.authors?.ifEmpty { null } ?: card.authors,
                    genre = found?.genre.orEmpty()
                )
            }
        }
        // одну песню издают много раз: в списке по дате нужна только последняя запись
        val latest = recordings.newestFirst().distinctBy { it.title.orEmpty().normalizeForMatch() }
        val covers = musicWebRepository.getRecordingCovers(latest.map { it.id })
        return latest.mapIndexed { index, recording ->
            val card = recording.toMusicCard(index, linksLoaded = true)
            card.copy(image = covers[recording.id] ?: card.image)
        }
    }

    private suspend fun getArtistAlbums(mbid: String): List<ObjectData.Card.Album> {
        val top = musicWebRepository.getTopReleaseGroups(mbid).getOrNull().orEmpty()
            .mapIndexed { index, group -> group.toAlbumCard(index) }
        val rest = musicWebRepository.getArtistReleaseGroups(mbid).getOrNull()?.items.orEmpty()
            .sortedByDescending { it.firstReleaseDate.orEmpty() }
            .mapIndexed { index, group -> group.toAlbumCard(top.size + index) }
        return mergeLocalAndWeb(top, rest)
    }

    private fun List<Recording>.newestFirst(): List<Recording> =
        filter { it.video != true }.sortedByDescending { it.firstReleaseDate.orEmpty() }

    // ───────────────────────────── альбом ─────────────────────────────

    fun getAlbumPage(card: ObjectData.Card.Album): Flow<AlbumPageState> = flow {
        val localTracks = objectRepository.getCardsByIds(card.songs).filterIsInstance<ObjectData.Card.Music>()
        val artistRef = (card.artistRefs() + localTracks.flatMap { it.artistRefs() }).firstOrNull()
        var state = AlbumPageState(
            album = card,
            artist = artistRef?.let { objectRepository.findArtist(it) ?: webArtistCard(it.musicBrainzId, it.name) },
            tracks = localTracks
        )
        emit(state)

        val externalId = card.externalId
            ?: card.id.takeIf { it.isLocalId() }?.let { matchingRepository.match(it.toLongId()) }
        val web = externalId?.let { musicWebRepository.getAlbum(it).getOrNull() }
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
            musicWebRepository.getArtistAvatar(artist.name)?.let {
                state = state.copy(artist = artist.copy(image = it))
            }
        }
        emit(state.copy(isLoading = false))
    }

    // ───────────────────────────── плейлист ─────────────────────────────

    fun getPlaylistPage(card: ObjectData.Card.Playlist): Flow<PlaylistPageState> = flow {
        emit(PlaylistPageState(cards = objectRepository.getCardsByIds(card.cardsList), isLoading = false))
    }

    // ───────────────────────────── «Смотреть все» ─────────────────────────────

    private val watchAllFlows = HashMap<WatchAllSource, Flow<PagingData<ObjectData.Card>>>()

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
            }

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
        val web = source.mbid?.let { getArtistTracks(it) }.orEmpty()
        return substituteLocal(local, web)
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
        val web = source.mbid?.let { getArtistAlbums(it) }.orEmpty()
        return substituteLocal(local, web).filter { it.isSingleOrEp == source.singles }
    }

    private suspend fun getMoreAlbums(source: WatchAllSource.ArtistAlbums, offset: Int): WebPage? {
        val mbid = source.mbid ?: return null
        val page = musicWebRepository.getArtistReleaseGroups(mbid, offset).getOrThrow()
        val cards = page.items.map { it.toAlbumCard() }.filter { it.isSingleOrEp == source.singles }
        return WebPage(cards, nextOffset = (offset + page.items.size).takeIf { page.items.isNotEmpty() && it < page.total })
    }
}
