package com.example.garden.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.garden.AniLibriaClient
import com.example.garden.MangaDexClient
import com.example.garden.R
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.TrackLinkEntity
import com.example.garden.musicplayer.artistRefs
import com.example.garden.musicplayer.formatArtistRef
import com.example.garden.repository.artists.ArtistsRepository
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.trackLinks.TrackLinkRepository
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.asReadOnly
import com.example.garden.utils.matching.mergeLocalAndWeb
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.search.buildFuzzyFtsQuery
import com.example.garden.utils.toMusicCard
import com.example.garden.utils.toObjectEntity
import com.example.garden.utils.withCoverFallback
import com.example.garden.utils.withKnownLink
import com.github.wirye.anilibriakt.model.Title
import com.github.wirye.mangaDexKt.model.Manga
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val SEARCH_LIMIT = 15

/** Сколько ждать полные данные карточки из MusicBrainz */
private val MUSIC_CARD_TIMEOUT = 25.seconds


data class SearchSection(
    @StringRes val titleId: Int,
    val cards: List<ObjectData.Card>,
    val isLoading: Boolean,
    /** Запрос пустой или слишком короткий */
    val isIdle: Boolean
)

sealed interface ListSearchState {
    data object Idle : ListSearchState
    data object Loading : ListSearchState
    data class Success(val items: List<ObjectEntity>) : ListSearchState
    data object Empty : ListSearchState
}

private data class SearchCardsState(
    val query: String = "",
    val isSearching: Boolean = false,
    val allowedTypes: List<ElementType> = emptyList()
)

private data class SearchArtistsState(
    val query: String = "",
    val isSearching: Boolean = false,
    val allowedTypes: List<ArtistType> = emptyList()
)

class SearchViewModel(
    private val objectRepository: ObjectRepository,
    private val artistsRepository: ArtistsRepository,
    private val musicWebRepository: MusicWebRepository,
    private val trackLinks: TrackLinkRepository
) : ViewModel() {

    private val searchCardsQuery = MutableStateFlow(SearchCardsState("", false, emptyList()))

    fun searchCards(query: String, allowedTypes: List<ElementType>) {
        searchCardsQuery.value = SearchCardsState(query, true, allowedTypes)
    }

    fun clearCardsSearch() {
        searchCardsQuery.value = SearchCardsState("", false, emptyList())
    }

    private val searchArtistsQuery = MutableStateFlow(SearchArtistsState("", false, emptyList()))

    fun searchArtists(query: String, allowedTypes: List<ArtistType>) {
        searchArtistsQuery.value = SearchArtistsState(query, true, allowedTypes)
    }

    fun clearArtistsSearch() {
        searchArtistsQuery.value = SearchArtistsState("", false, emptyList())
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchArtistsFlow: Flow<List<ObjectData.Card.Artist>> = searchArtistsQuery
        .debounce { if (it.isSearching) 300.milliseconds else 0.milliseconds }
        .distinctUntilChanged()
        .flatMapLatest {
            if (it.isSearching) {
                artistsRepository.searchArtists(
                    buildFuzzyFtsQuery(it.query.replace(" ", "")),
                    it.allowedTypes
                )
            } else {
                flowOf(emptyList())
            }
        }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchCardsFlow: Flow<PagingData<ObjectEntity>> = searchCardsQuery
        .debounce { if (it.isSearching) 300.milliseconds else 0.milliseconds }
        .distinctUntilChanged()
        .flatMapLatest {
            if (it.isSearching) {
                objectRepository.searchCards(
                    buildFuzzyFtsQuery(it.query.replace(" ", "")),
                    it.allowedTypes
                )
            } else {
                flowOf(PagingData.empty())
            }
        }
        .cachedIn(viewModelScope)

    private val globalSearchQuery = MutableStateFlow(Pair("", false))

    fun globalSearch(query: String) {
        globalSearchQuery.value = Pair(query, true)
    }

    fun clearGlobalSearch() {
        globalSearchQuery.value = Pair("", false)
    }

    /**
     * Общая часть всех поисков: ждём, пока допишут запрос, а ошибку и долгий ответ считаем пустым результатом.
     *
     * @param timeout null, если [search] следит за временем сам
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun searchFlow(
        queries: Flow<Pair<String, Boolean>>,
        pause: Duration = 1500.milliseconds,
        timeout: Duration? = 10.seconds,
        search: suspend (String) -> Result<List<ObjectEntity>>
    ): Flow<ListSearchState> = queries.flatMapLatest { (query, isEnabled) ->
        val cleanQuery = query.trim()
        if (isEnabled && cleanQuery.length >= 3) {
            flow<ListSearchState> {
                emit(ListSearchState.Loading)
                delay(pause)
                val result = if (timeout == null) search(cleanQuery)
                else withTimeoutOrNull(timeout) { search(cleanQuery) }
                val items = result?.getOrNull().orEmpty()
                // библиотеки превращают отмену в обычную ошибку: устаревший запрос не должен ничего показать
                currentCoroutineContext().ensureActive()
                emit(if (items.isNotEmpty()) ListSearchState.Success(items) else ListSearchState.Empty)
            }
        } else {
            flowOf(ListSearchState.Idle)
        }
    }

    private suspend fun searchAniLibria(query: String): Result<List<ObjectEntity>> =
        AniLibriaClient.search.search(query, SEARCH_LIMIT).map { releases ->
            releases.mapIndexed { index, title ->
                title.toObjectEntity(position = index, sourceType = EntitySourceType.Web)
            }
        }

    private suspend fun searchMangaDex(query: String): Result<List<ObjectEntity>> =
        MangaDexClient.manga.searchManga(title = query, limit = SEARCH_LIMIT).map { releases ->
            releases.items.mapIndexed { index, title ->
                title.toObjectEntity(position = index, sourceType = EntitySourceType.Web)
            }
        }

    // ───────────────────────────── MusicBrainz ─────────────────────────────

    /** Повторы и таймауты здесь не нужны: ими занимается [MusicWebRepository] */
    private fun searchMusicBrainzFlow(
        queries: Flow<Pair<String, Boolean>>,
        elementType: ElementType
    ): Flow<ListSearchState> = searchFlow(queries, timeout = null) { query ->
        when (elementType) {
            ElementType.MusicCard -> musicWebRepository.searchTracks(query, SEARCH_LIMIT)
            ElementType.AlbumCard -> musicWebRepository.searchAlbums(query, SEARCH_LIMIT)
            ElementType.ArtistCard -> musicWebRepository.searchArtists(query, SEARCH_LIMIT)
            else -> Result.success(emptyList())
        }
    }

    // ───────────────────────────── общий поиск ─────────────────────────────

    @OptIn(ExperimentalCoroutinesApi::class)
    private val localSearchFlow: Flow<ListSearchState> = globalSearchQuery
        .flatMapLatest { (query, isEnabled) ->
            val cleanQuery = query.trim()
            if (isEnabled && cleanQuery.length >= 3) {
                flow<ListSearchState> {
                    emit(ListSearchState.Loading)

                    delay(300.milliseconds)

                    objectRepository.globalSearch(
                        query = buildFuzzyFtsQuery(
                            cleanQuery.replace(
                                " ",
                                ""
                            )
                        )
                    )
                        .collect { list ->
                            if (list.isNotEmpty()) {
                                emit(ListSearchState.Success(list))
                            } else {
                                emit(ListSearchState.Empty)
                            }
                        }
                }
            } else {
                flowOf(ListSearchState.Idle)
            }
        }

    /** Имя → картинка. Живёт дольше одного поиска, чтобы аватарки не мигали при каждом обновлении разделов */
    private val avatars = ConcurrentHashMap<String, ImageData>()

    /** Одноимённых артистов бывает много (Ado): того, кого слушают больше всех, ставим первым, как только узнаем. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val artistsSearchFlow: Flow<ListSearchState> =
        searchMusicBrainzFlow(globalSearchQuery, ElementType.ArtistCard)
            .transformLatest { state ->
                emit(state)
                if (state !is ListSearchState.Success) return@transformLatest

                val query = globalSearchQuery.value.first.normalizeForMatch()
                val namesakes = state.items.filter { it.name.normalizeForMatch() == query }.mapNotNull { it.externalId }
                if (namesakes.size < 2) return@transformLatest

                val popular = musicWebRepository.pickMostListened(namesakes) ?: return@transformLatest
                emit(ListSearchState.Success(state.items.sortedByDescending { it.externalId == popular }))
            }

    /** Разделы результатов: по типам, а не по источникам. Плейлисты бывают только локальные. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val searchSections: Flow<List<SearchSection>> = combine(
        localSearchFlow,
        combine(
            searchMusicBrainzFlow(globalSearchQuery, ElementType.MusicCard),
            artistsSearchFlow,
            searchMusicBrainzFlow(globalSearchQuery, ElementType.AlbumCard),
            searchFlow(globalSearchQuery, search = ::searchAniLibria),
            searchFlow(globalSearchQuery, search = ::searchMangaDex)
        ) { it.toList() },
        trackLinks.links
    ) { local, (tracks, artists, albums, anime, manga), links ->
        listOf(
            section(ElementType.MusicCard, R.string.searchTracks, local, tracks).withKnownLinks(links),
            section(ElementType.ArtistCard, R.string.searchArtists, local, artists),
            section(ElementType.AlbumCard, R.string.searchAlbums, local, albums),
            section(ElementType.AnimeCard, R.string.Anime, local, anime),
            section(ElementType.MangaCard, R.string.Manga, local, manga),
            section(ElementType.PlaylistCard, R.string.searchPlaylists, local, web = ListSearchState.Empty)
        )
    }.conflate().transformLatest { sections ->
        emit(sections.withKnownAvatars())
        // картинок артистов в MusicBrainz нет: они приходят из Deezer по одной, и у локальных карточек тоже
        sections.artistsWithoutImage().forEach { artist ->
            if (avatars.containsKey(artist.name.normalizeForMatch())) return@forEach
            avatars[artist.name.normalizeForMatch()] = musicWebRepository.getArtistAvatar(artist.name) ?: return@forEach
            emit(sections.withKnownAvatars())
        }
    }

    /** Deezer ищет по имени, поэтому из одноимённых артистов картинка достаётся только первому, самому популярному. */
    private fun List<SearchSection>.artistsWithoutImage(): List<ObjectData.Card.Artist> =
        flatMap { it.cards }.filterIsInstance<ObjectData.Card.Artist>()
            .filter { it.artistType == ArtistType.Music }
            .distinctBy { it.name.normalizeForMatch() }
            .filter { it.image.isNull() }

    private fun List<SearchSection>.withKnownAvatars(): List<SearchSection> {
        val found = artistsWithoutImage()
            .mapNotNull { artist -> avatars[artist.name.normalizeForMatch()]?.let { artist.id to it } }
            .toMap()
        if (found.isEmpty()) return this
        return map { section ->
            section.copy(
                cards = section.cards.map { card ->
                    val avatar = found[card.id]
                    if (card is ObjectData.Card.Artist && avatar != null) card.copy(image = avatar) else card
                }
            )
        }
    }

    private suspend fun section(
        type: ElementType,
        titleId: Int,
        local: ListSearchState,
        web: ListSearchState
    ): SearchSection {
        val localCards = local.itemsOrEmpty().filter { it.elementType == type }.toCards()
        val webItems = web.itemsOrEmpty()

        // Локальная версия могла не попасть в результаты, если названа иначе: ищем её в БД по id источника
        val linked = objectRepository.getByExternalIds(webItems.mapNotNull { it.externalId }, type)
            .associateBy { it.externalId }
        val webCards = webItems.map { linked[it.externalId] ?: it }.toCards().withLocalAuthors()

        return SearchSection(
            titleId = titleId,
            cards = mergeLocalAndWeb(localCards, webCards).distinctBy { it.id },
            isLoading = local is ListSearchState.Loading || web is ListSearchState.Loading,
            isIdle = local is ListSearchState.Idle
        )
    }

    private fun SearchSection.withKnownLinks(links: Map<String, TrackLinkEntity>): SearchSection =
        copy(cards = cards.map { it.withKnownLink(links) })

    /** Если артист сохранён, его имя показываем так, как оно записано у пользователя. */
    private suspend fun List<ObjectData.Card>.withLocalAuthors(): List<ObjectData.Card> {
        val mbids = flatMap { card -> card.artistRefs().mapNotNull { it.musicBrainzId } }
        if (mbids.isEmpty()) return this
        val names = objectRepository.getByExternalIds(mbids, ElementType.ArtistCard)
            .associate { it.externalId to it.name }
        if (names.isEmpty()) return this
        return map { card ->
            val refs = card.artistRefs()
            if (refs.none { it.musicBrainzId in names }) card
            else card.copyWithAuthors(
                refs.map { formatArtistRef(names[it.musicBrainzId] ?: it.name, it.musicBrainzId) }
            )
        }
    }

    private fun List<ObjectEntity>.toCards(): List<ObjectData.Card> =
        mapNotNull { (it.info.injectLocalObjectEntityData(it) as? ObjectData.Card)?.withCoverFallback() }
            .map { it.asReadOnly() }
            .filterIsInstance<ObjectData.Card>()

    private fun ListSearchState.itemsOrEmpty(): List<ObjectEntity> =
        (this as? ListSearchState.Success)?.items.orEmpty()

    // ───────────────────────────── ручное связывание ─────────────────────────────

    private val searchQueryForLinking = MutableStateFlow(Pair("", false))

    fun linkingSearch(query: String) {
        searchQueryForLinking.value = Pair(query, true)
    }

    fun clearLinkingSearch() {
        searchQueryForLinking.value = Pair("", false)
    }

    val linkingAniLibriaSearchFlow: Flow<ListSearchState> =
        searchFlow(searchQueryForLinking, search = ::searchAniLibria)

    val linkingMangaDexSearchFlow: Flow<ListSearchState> =
        searchFlow(searchQueryForLinking, search = ::searchMangaDex)

    /** @param elementType трек, альбом или артист */
    fun linkingMusicBrainzSearchFlow(elementType: ElementType): Flow<ListSearchState> =
        searchMusicBrainzFlow(searchQueryForLinking, elementType)

    /** Полные данные выбранной карточки: в поиске у артиста нет аватарки, а у трека ссылки. */
    suspend fun getMusicBrainzCard(card: ObjectData.Card): ObjectData.Card {
        val mbid = card.externalId ?: return card
        return withTimeoutOrNull(MUSIC_CARD_TIMEOUT) {
            when (card) {
                is ObjectData.Card.Music -> musicWebRepository.getRecording(mbid).getOrNull()?.toMusicCard(linksLoaded = true)
                is ObjectData.Card.Album -> musicWebRepository.getAlbum(mbid).getOrNull()?.album
                is ObjectData.Card.Artist -> musicWebRepository.getArtistAvatar(card.name)?.let { card.copy(image = it) }
                else -> null
            }
        } ?: card
    }

    suspend fun getAniLibriaRelease(id: Long): Result<Title> {
        val result = withTimeoutOrNull(10.seconds) {
            AniLibriaClient.releases.getRelease(id)
        }

        return result ?: Result.failure(Exception())
    }

    suspend fun getMangaDexRelease(id: String): Result<Manga> {
        val result = withTimeoutOrNull(10.seconds) {
            MangaDexClient.manga.getManga(id)
        }

        return result ?: Result.failure(Exception())
    }
}