package com.example.garden.repository.queue

import android.content.Context
import androidx.core.content.edit
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.filter
import androidx.paging.map
import com.example.garden.database.dao.WebObjectDataDao
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.MusicGenre
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.WebObjectWithLocal
import com.example.garden.database.entities.toCard
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.artistRefs
import com.example.garden.musicplayer.format
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.recommendations.RecommendationRepository
import com.example.garden.repository.recommendations.RecommendationSeed
import com.example.garden.repository.webObjects.WebObjectsUpdater
import com.example.garden.utils.isLocalId
import com.example.garden.utils.isPlayable
import com.example.garden.utils.toLongId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Сколько рекомендаций держим впереди и по сколько добавляем */
private const val RECOMMENDATIONS = 20

private const val KEY_CURRENT = "currentId"
private const val KEY_POSITION = "positionMs"
private const val KEY_WITH_RECOMMENDATIONS = "withRecommendations"
private const val KEY_RADIO_ARTIST = "radioArtist"

class QueueRepositoryImpl(
    context: Context,
    private val scope: CoroutineScope,
    private val dao: WebObjectDataDao,
    private val updater: WebObjectsUpdater,
    private val objectRepository: ObjectRepository,
    private val musicWebRepository: MusicWebRepository,
    private val recommendationRepository: RecommendationRepository
) : QueueRepository {

    private val prefs = context.getSharedPreferences("music_queue", Context.MODE_PRIVATE)

    private val _currentId = MutableStateFlow(prefs.getLong(KEY_CURRENT, -1L).takeIf { it > 0L })
    override val currentId: StateFlow<Long?> = _currentId.asStateFlow()

    private val _starts = MutableSharedFlow<QueueStart>(extraBufferCapacity = 8)
    override val starts: SharedFlow<QueueStart> = _starts.asSharedFlow()

    private val startMutex = Mutex()
    private var recommendationsJob: Job? = null

    override val entries: Flow<List<QueueEntry>> =
        dao.getByCollectionTypes(listOf(CollectionType.Queue))
            .map { rows -> rows.mapNotNull { it.toEntry() } }
            .distinctUntilChanged()

    override fun getPaging(): Flow<PagingData<QueueEntry>> = Pager(
        config = PagingConfig(pageSize = RECOMMENDATIONS, enablePlaceholders = false, prefetchDistance = 5),
        pagingSourceFactory = { dao.getPaging(CollectionType.Queue, listOf(ElementType.MusicCard)) }
    ).flow.map { pagingData ->
        pagingData.filter { it.toEntry() != null }.map { requireNotNull(it.toEntry()) }
    }

    override suspend fun getEntries(): List<QueueEntry> =
        dao.getAllWithLocal(CollectionType.Queue).mapNotNull { it.toEntry() }

    private fun WebObjectWithLocal.toEntry(): QueueEntry? {
        val card = toCard() as? ObjectData.Card.Music ?: return null
        // у локальной карточки может не быть файла: тогда играет найденная для этой строки ссылка
        val playable = if (card.isPlayable) card
        else card.copy(song = (web.info as? ObjectData.Card.Music)?.song ?: card.song)
        return QueueEntry(web.id, playable)
    }

    override suspend fun resolvePlayable(card: ObjectData.Card.Music): PlayableResult {
        val known = localVersion(card) ?: card
        if (known.isPlayable) return PlayableResult.Success(known)
        val mbid = known.externalId ?: return PlayableResult.NoLink
        return musicWebRepository.findYouTubeUrl(mbid).fold(
            onSuccess = { url ->
                if (url == null) PlayableResult.NoLink
                else PlayableResult.Success(known.copy(song = LinkData.Url(url)))
            },
            onFailure = { PlayableResult.NetworkError }
        )
    }

    private suspend fun localVersion(card: ObjectData.Card.Music): ObjectData.Card.Music? =
        if (card.id.isLocalId() && card.id.toLongId() > 0L) {
            objectRepository.getRootObjectById(card.id.toLongId()) as? ObjectData.Card.Music
        } else {
            card.externalId?.let { objectRepository.getByExternalId(it, ElementType.MusicCard) }
                ?.let { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card.Music }
        }

    override suspend fun start(card: ObjectData.Card.Music, source: QueueSource) = startMutex.withLock {
        recommendationsJob?.cancel()

        val tracks: List<ObjectData.Card.Music>
        val startIndex: Int
        when (source) {
            is QueueSource.Album -> {
                val rest = source.tracks.dropWhile { !it.isSameTrack(card) }.drop(1)
                tracks = listOf(card) + rest.filter { it.isPlayable }
                startIndex = 0
            }

            is QueueSource.Playlist -> {
                val index = source.tracks.indexOfFirst { it.isSameTrack(card) }
                val before = source.tracks.take(index.coerceAtLeast(0)).filter { it.isPlayable }
                tracks = before + card + source.tracks.drop(index + 1).filter { it.isPlayable }
                startIndex = before.size
            }

            is QueueSource.Single, is QueueSource.ArtistRadio -> {
                tracks = listOf(card)
                startIndex = 0
            }
        }

        val ids = updater.replaceQueue(tracks)
        prefs.edit {
            putBoolean(KEY_WITH_RECOMMENDATIONS, source !is QueueSource.Playlist)
            putString(KEY_RADIO_ARTIST, (source as? QueueSource.ArtistRadio)?.artist?.format())
        }
        val startId = ids[startIndex]
        savePosition(0L)
        setCurrent(startId)
        _starts.emit(QueueStart(id = startId, positionMs = 0L, playWhenReady = true))
        keepRecommendationsAhead()
    }

    override suspend fun findRadioTrack(artist: ArtistRef): ObjectData.Card.Music? =
        recommendationRepository.recommend(RecommendationSeed(listOf(artist)), emptyList(), withPopular = false)
            .firstOrNull()

    override suspend fun findSimilarTrack(card: ObjectData.Card.Music): ObjectData.Card.Music? =
        recommendationRepository.recommend(seedOf(card, radioArtist = null), exclude = listOf(card)).firstOrNull()

    override suspend fun playNext(card: ObjectData.Card.Music) {
        updater.insertIntoQueue(card, afterId = _currentId.value)
    }

    override suspend fun move(id: Long, toIndex: Int) = updater.moveInQueue(id, toIndex)

    // ───────────────────────────── рекомендации ─────────────────────────────

    private fun keepRecommendationsAhead() = addRecommendations { ahead -> RECOMMENDATIONS - ahead }

    override fun loadMore() = addRecommendations { RECOMMENDATIONS }

    /** @param amount сколько добавить, если впереди уже стоит столько треков */
    private fun addRecommendations(amount: (ahead: Int) -> Int) {
        if (!prefs.getBoolean(KEY_WITH_RECOMMENDATIONS, false) || recommendationsJob?.isActive == true) return
        recommendationsJob = scope.launch {
            val queue = getEntries()
            val index = queue.indexOfFirst { it.id == _currentId.value }
            val current = queue.getOrNull(index)?.card ?: return@launch
            val needed = amount(queue.lastIndex - index)
            if (needed <= 0) return@launch

            val radioArtist = prefs.getString(KEY_RADIO_ARTIST, null)?.let { parseArtistRef(it) }
            recommendationRepository.recommend(seedOf(current, radioArtist), queue.map { it.card })
                .take(needed)
                .collect { updater.appendToQueue(listOf(it)) }
        }
    }

    private fun seedOf(track: ObjectData.Card.Music, radioArtist: ArtistRef?) = RecommendationSeed(
        artists = radioArtist?.let { listOf(it) } ?: track.artistRefs(),
        genres = if (radioArtist != null) emptyList() else track.genre.filterIsInstance<MusicGenre>()
    )

    // ───────────────────────────── позиция ─────────────────────────────

    override fun onCurrentChanged(id: Long) {
        if (_currentId.value == id) return
        setCurrent(id)
        savePosition(0L)
        keepRecommendationsAhead()
    }

    private fun setCurrent(id: Long?) {
        _currentId.value = id
        prefs.edit { putLong(KEY_CURRENT, id ?: -1L) }
    }

    override fun savePosition(positionMs: Long) = prefs.edit { putLong(KEY_POSITION, positionMs) }

    override fun getSavedPosition(): Long = prefs.getLong(KEY_POSITION, 0L)

    override suspend fun clear() = startMutex.withLock {
        recommendationsJob?.cancel()
        updater.clearQueue()
        setCurrent(null)
        savePosition(0L)
    }
}

private fun ObjectData.Card.Music.isSameTrack(other: ObjectData.Card.Music): Boolean =
    id == other.id || (externalId != null && externalId == other.externalId)
