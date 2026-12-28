package com.example.garden.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.garden.AniLibriaClient
import com.example.garden.MangaDexClient
import com.example.garden.MusicBrainzClient
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.repository.artists.ArtistsRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.utils.search.buildFuzzyFtsQuery
import com.example.garden.utils.toObjectEntity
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.TimeoutException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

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
    private val artistsRepository: ArtistsRepository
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
        globalSearchQuery.value = Pair(query.trim(), true)
    }

    fun clearGlobalSearch() {
        globalSearchQuery.value = Pair("", false)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val localSearchFlow: Flow<ListSearchState> = globalSearchQuery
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

    @OptIn(ExperimentalCoroutinesApi::class)
    val aniLibriaSearchFlow: Flow<ListSearchState> = globalSearchQuery
        .flatMapLatest { (query, isEnabled) ->
            val cleanQuery = query.trim()
            if (isEnabled && cleanQuery.length >= 3) {
                flow<ListSearchState> {
                    emit(ListSearchState.Loading)

                    delay(1500.milliseconds)

                    try {
                        val response = withTimeoutOrNull(10.seconds) {
                            AniLibriaClient.search.search(cleanQuery, 15)
                        }

                        if (response != null) {
                            response.onSuccess { releases ->
                                val entities = releases.mapIndexed { index, title ->
                                    title.toObjectEntity(
                                        position = index,
                                        sourceType = EntitySourceType.Web
                                    )
                                }
                                if (entities.isNotEmpty()) {
                                    emit(ListSearchState.Success(entities))
                                } else {
                                    emit(ListSearchState.Empty)
                                }
                            }.onFailure {
                                emit(ListSearchState.Empty)
                            }
                        } else {
                            emit(ListSearchState.Empty)
                        }
                    } catch (_: Exception) {
                        emit(ListSearchState.Empty)
                    }
                }
            } else {
                flowOf(ListSearchState.Idle)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val mangaDexSearchFlow: Flow<ListSearchState> = globalSearchQuery
        .flatMapLatest { (query, isEnabled) ->
            val cleanQuery = query.trim()
            if (isEnabled && cleanQuery.length >= 3) {
                flow<ListSearchState> {
                    emit(ListSearchState.Loading)

                    delay(1500.milliseconds)

                    try {
                        val response = withTimeoutOrNull(10.seconds) {
                            MangaDexClient.manga.searchManga(title = cleanQuery, limit = 15)
                        }

                        if (response != null) {
                            response.onSuccess { releases ->
                                val entities = releases.items.mapIndexed { index, title ->
                                    title.toObjectEntity(
                                        position = index,
                                        sourceType = EntitySourceType.Web
                                    )
                                }
                                if (entities.isNotEmpty()) {
                                    emit(ListSearchState.Success(entities))
                                } else {
                                    emit(ListSearchState.Empty)
                                }
                            }.onFailure {
                                emit(ListSearchState.Empty)
                            }
                        } else {
                            emit(ListSearchState.Empty)
                        }
                    } catch (_: Exception) {
                        emit(ListSearchState.Empty)
                    }
                }
            } else {
                flowOf(ListSearchState.Idle)
            }
        }

    private enum class MbCategory(val endpoint: String) {
        RECORDING("recording"),
        ARTIST("artist"),
        RELEASE_GROUP("release-group")
    }

    // В musicBrainz-kt 1.1.4 параметр code не является свойством исключения.
    // Извлекаем статус только у ServerErrorException, не из произвольного текста ответа.
    private val mbStatusPattern = Regex("""\b[45]\d{2}\b""")

    // Единственный сборщик в stateIn. Пауза сохраняется при смене поисковой строки.
    private var mbResumeAt = TimeSource.Monotonic.markNow()

    private suspend fun loadMbCategory(
        category: MbCategory,
        query: String,
        offset: Int
    ): List<ObjectEntity> {
        val search = MusicBrainzClient.search
        return when (category) {
            MbCategory.RECORDING ->
                search.searchRecordings(title = query, limit = 5).getOrThrow().items
                    .mapIndexed { i, row -> row.toObjectEntity(position = offset + i) }

            MbCategory.ARTIST ->
                search.searchArtists(query = query, limit = 5).getOrThrow().items
                    .mapIndexed { i, row -> row.toObjectEntity(position = offset + i) }

            MbCategory.RELEASE_GROUP ->
                search.searchReleaseGroups(query = query, limit = 5).getOrThrow().items
                    .mapIndexed { i, row -> row.toObjectEntity(position = offset + i) }
        }
    }

    private fun searchMusicBrainz(query: String): Flow<ListSearchState> = flow {
        emit(ListSearchState.Loading)
        delay(1500.milliseconds) // Даём пользователю закончить ввод.

        val items = mutableListOf<ObjectEntity>()
        val pending = MbCategory.entries.toMutableList()
        val started = TimeSource.Monotonic.markNow()
        val budget = 35.seconds
        val maxAttempts = 3

        // За один проход каждую категорию запрашиваем не более одного раза.
        // Успешный ответ, в том числе с нулём совпадений, больше не повторяем.
        rounds@ for (attempt in 1..maxAttempts) {
            for (category in pending.toList()) {
                currentCoroutineContext().ensureActive()
                val wait = -mbResumeAt.elapsedNow()
                if (wait.isPositive()) {
                    if (started.elapsedNow() + wait >= budget) break@rounds
                    delay(wait)
                }

                val remaining = budget - started.elapsedNow()
                if (!remaining.isPositive()) break@rounds
                val label = "${category.endpoint} attempt=$attempt/$maxAttempts"
                val callStart = TimeSource.Monotonic.markNow()
                val rows = try {
                    // getOrThrow внутри таймаута восстанавливает в том числе отмену,
                    // которую runCatching библиотеки может вернуть в Result.failure.
                    withTimeoutOrNull(minOf(10.seconds, remaining)) {
                        loadMbCategory(category, query, items.size)
                    } ?: throw TimeoutException()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    val status = if (e is MusicBrainzException.ServerErrorException) {
                        mbStatusPattern.find(e.message.orEmpty())?.value?.toIntOrNull()
                    } else null

                    val transient = when (status) {
                        408, 429, 500, 502, 503, 504 -> true
                        null -> e is IOException || e is TimeoutException
                        else -> false
                    }
                    val reason = status?.let { "HTTP $it" } ?: e.javaClass.simpleName
                    if (transient) {
                        // Ограничитель библиотеки уже разносит обычные вызовы на 1,5 с.
                        // При сбое даём передышку всему поиску, включая другие категории.
                        val cooldown = (2 * attempt).seconds
                        mbResumeAt = TimeSource.Monotonic.markNow() + cooldown
                        Log.w("MusicBrainz", "$label $reason in ${callStart.elapsedNow()}, pause=$cooldown")
                    } else {
                        pending.remove(category)
                        Log.w("MusicBrainz", "$label $reason, no retry")
                    }
                    continue
                }

                currentCoroutineContext().ensureActive()
                pending.remove(category)
                Log.d("MusicBrainz", "$label count=${rows.size} in ${callStart.elapsedNow()}")
                if (rows.isNotEmpty()) {
                    items.addAll(rows)
                    // Новый снимок списка. Поздние ответы не меняют уже выданные позиции.
                    emit(ListSearchState.Success(items.toList()))
                }
            }
            if (pending.isEmpty()) break
        }

        if (pending.isNotEmpty()) {
            Log.w("MusicBrainz", "Search stopped after ${started.elapsedNow()}, pending=$pending")
        }
        if (items.isEmpty()) emit(ListSearchState.Empty)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val musicBrainzSearchFlow: Flow<ListSearchState> = globalSearchQuery
        .flatMapLatest { (query, isEnabled) ->
            // globalSearch уже вызывает trim().
            if (isEnabled && query.length >= 3) searchMusicBrainz(query)
            else flowOf(ListSearchState.Idle)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = 0,
                replayExpirationMillis = 0
            ),
            initialValue = ListSearchState.Idle
        )

    private val searchQueryForLinking = MutableStateFlow(Pair("", false))

    fun linkingSearch(query: String) {
        searchQueryForLinking.value = Pair(query, true)
    }

    fun clearLinkingSearch() {
        searchQueryForLinking.value = Pair("", false)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val linkingAniLibriaSearchFlow: Flow<ListSearchState> = searchQueryForLinking
        .flatMapLatest { (query, isEnabled) ->
            val cleanQuery = query.trim()
            if (isEnabled && cleanQuery.length >= 3) {
                flow<ListSearchState> {
                    emit(ListSearchState.Loading)

                    delay(1500.milliseconds)

                    try {
                        val response = withTimeoutOrNull(10.seconds) {
                            AniLibriaClient.search.search(cleanQuery, 15)
                        }

                        if (response != null) {
                            response.onSuccess { releases ->
                                val entities = releases.mapIndexed { index, title ->
                                    title.toObjectEntity(
                                        position = index,
                                        sourceType = EntitySourceType.Web
                                    )
                                }
                                if (entities.isNotEmpty()) {
                                    emit(ListSearchState.Success(entities))
                                } else {
                                    emit(ListSearchState.Empty)
                                }
                            }.onFailure {
                                emit(ListSearchState.Empty)
                            }
                        } else {
                            emit(ListSearchState.Empty)
                        }
                    } catch (_: Exception) {
                        emit(ListSearchState.Empty)
                    }
                }
            } else {
                flowOf(ListSearchState.Idle)
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val linkingMangaDexSearchFlow: Flow<ListSearchState> = searchQueryForLinking
        .flatMapLatest { (query, isEnabled) ->
            val cleanQuery = query.trim()
            if (isEnabled && cleanQuery.length >= 3) {
                flow<ListSearchState> {
                    emit(ListSearchState.Loading)

                    delay(1500.milliseconds)

                    try {
                        val response = withTimeoutOrNull(10.seconds) {
                            MangaDexClient.manga.searchManga(cleanQuery, limit = 15).map { it.items }
                        }

                        if (response != null) {
                            response.onSuccess { releases ->
                                val entities = releases.mapIndexed { index, title ->
                                    title.toObjectEntity(
                                        position = index,
                                        sourceType = EntitySourceType.Web
                                    )
                                }
                                if (entities.isNotEmpty()) {
                                    emit(ListSearchState.Success(entities))
                                } else {
                                    emit(ListSearchState.Empty)
                                }
                            }.onFailure {
                                emit(ListSearchState.Empty)
                            }
                        } else {
                            emit(ListSearchState.Empty)
                        }
                    } catch (_: Exception) {
                        emit(ListSearchState.Empty)
                    }
                }
            } else {
                flowOf(ListSearchState.Idle)
            }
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
