package com.example.garden.viewmodel

import android.util.Log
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
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.musicplayer.artistRefs
import com.example.garden.musicplayer.formatArtistRef
import com.example.garden.repository.artists.ArtistsRepository
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.utils.asReadOnly
import com.example.garden.utils.matching.mergeLocalAndWeb
import com.example.garden.utils.search.buildFuzzyFtsQuery
import com.example.garden.utils.toMusicCard
import com.example.garden.utils.toObjectEntity
import com.example.garden.utils.withCoverFallback
import com.github.wirye.anilibriakt.model.Title
import com.github.wirye.mangaDexKt.model.Manga
import com.github.wirye.musicBrainzkt.exception.MusicBrainzException
import kotlinx.coroutines.CancellationException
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
import java.io.IOException
import java.util.concurrent.TimeoutException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val SEARCH_LIMIT = 15

/** Сколько ждать полные данные карточки из MusicBrainz */
private val MUSIC_CARD_TIMEOUT = 25.seconds

private const val MB_MAX_ATTEMPTS = 3

/** Время на одну попытку. Сюда входит и очередь библиотеки: она отправляет не больше запроса в 1,5 секунды */
private val MB_ATTEMPT_TIMEOUT = 15.seconds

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
    private val musicWebRepository: MusicWebRepository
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

    // В musicBrainz-kt параметр code не является свойством исключения.
    // Извлекаем статус только у ServerErrorException, не из произвольного текста ответа.
    private val mbStatusPattern = Regex("""\b[45]\d{2}\b""")

    // Пауза после перегрузки общая для всех поисков и сохраняется при смене поисковой строки.
    private var mbResumeAt = TimeSource.Monotonic.markNow()

    private fun searchMusicBrainzFlow(
        queries: Flow<Pair<String, Boolean>>,
        elementType: ElementType
    ): Flow<ListSearchState> = searchFlow(queries, timeout = null) { query ->
        when (elementType) {
            ElementType.MusicCard -> retryMusicBrainz("recording") { musicWebRepository.searchTracks(query, SEARCH_LIMIT) }
            ElementType.AlbumCard -> retryMusicBrainz("release-group") { musicWebRepository.searchAlbums(query, SEARCH_LIMIT) }
            ElementType.ArtistCard -> retryMusicBrainz("artist") { musicWebRepository.searchArtists(query, SEARCH_LIMIT) }
            else -> Result.success(emptyList())
        }
    }

    /**
     * До [MB_MAX_ATTEMPTS] попыток, если сбой временный: нет связи, таймаут, перегрузка сервера.
     * Успешный ответ, в том числе с нулём совпадений, не повторяется.
     */
    private suspend fun <T : Any> retryMusicBrainz(name: String, request: suspend () -> Result<T>): Result<T> {
        var lastError: Exception? = null
        for (attempt in 1..MB_MAX_ATTEMPTS) {
            // Пока ждём, другой поиск может продлить паузу.
            while (mbResumeAt.hasNotPassedNow()) delay(-mbResumeAt.elapsedNow())

            val error = try {
                val value = withTimeoutOrNull(MB_ATTEMPT_TIMEOUT) { request().getOrThrow() } ?: throw TimeoutException()
                return Result.success(value)
            } catch (e: Exception) {
                // Отменили сам поиск: выходим. Отмена, пришедшая изнутри HTTP-клиента, это обычный сбой.
                currentCoroutineContext().ensureActive()
                e
            }
            lastError = error

            val status = if (error is MusicBrainzException.ServerErrorException) {
                mbStatusPattern.find(error.message.orEmpty())?.value?.toIntOrNull()
            } else null
            val isTransient = when (status) {
                408, 429, 500, 502, 503, 504 -> true
                null -> error is IOException || error is TimeoutException || error is CancellationException
                else -> false
            }
            val reason = status?.let { "HTTP $it" } ?: error.javaClass.simpleName
            Log.w("MusicBrainz", "$name attempt=$attempt/$MB_MAX_ATTEMPTS $reason, transient=$isTransient")

            if (!isTransient) break
            if (status == 429 || status == 503) {
                // При превышении частоты MusicBrainz отклоняет все запросы, поэтому ждут все поиски.
                val until = TimeSource.Monotonic.markNow() + (2 * attempt).seconds
                if (until > mbResumeAt) mbResumeAt = until
            } else if (attempt < MB_MAX_ATTEMPTS) {
                delay(attempt.seconds)
            }
        }
        return Result.failure(lastError ?: TimeoutException())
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

    /** Аватарки в MusicBrainz нет: карточки показываются сразу, а картинки из Deezer дописываются по одной. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val artistsSearchFlow: Flow<ListSearchState> =
        searchMusicBrainzFlow(globalSearchQuery, ElementType.ArtistCard)
            .transformLatest { state ->
                emit(state)
                if (state is ListSearchState.Success) {
                    val items = state.items.toMutableList()
                    items.indices.forEach { index ->
                        val artist = items[index].info as? ObjectData.Card.Artist ?: return@forEach
                        val avatar = musicWebRepository.getArtistAvatar(artist.name) ?: return@forEach
                        items[index] = items[index].copy(info = artist.copy(image = avatar))
                        emit(ListSearchState.Success(items.toList()))
                    }
                }
            }

    /** Разделы результатов: по типам, а не по источникам. Плейлисты бывают только локальные. */
    val searchSections: Flow<List<SearchSection>> = combine(
        localSearchFlow,
        combine(
            searchMusicBrainzFlow(globalSearchQuery, ElementType.MusicCard),
            artistsSearchFlow,
            searchMusicBrainzFlow(globalSearchQuery, ElementType.AlbumCard),
            searchFlow(globalSearchQuery, search = ::searchAniLibria),
            searchFlow(globalSearchQuery, search = ::searchMangaDex)
        ) { it.toList() }
    ) { local, (tracks, artists, albums, anime, manga) ->
        listOf(
            section(ElementType.MusicCard, R.string.searchTracks, local, tracks),
            section(ElementType.ArtistCard, R.string.searchArtists, local, artists),
            section(ElementType.AlbumCard, R.string.searchAlbums, local, albums),
            section(ElementType.AnimeCard, R.string.Anime, local, anime),
            section(ElementType.MangaCard, R.string.Manga, local, manga),
            section(ElementType.PlaylistCard, R.string.searchPlaylists, local, web = ListSearchState.Empty)
        )
    }.conflate()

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