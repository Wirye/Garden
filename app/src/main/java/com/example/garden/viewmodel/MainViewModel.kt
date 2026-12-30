package com.example.garden.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.garden.Layer
import com.example.garden.database.ObjectWithChilds2
import com.example.garden.database.entities.CarouselType
import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.EpisodeInfo
import com.example.garden.database.entities.LayoutType
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.PageType
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.repository.downloads.DownloadRepository
import com.example.garden.repository.history.HistoryRepository
import com.example.garden.repository.matching.MatchingRepository
import com.example.garden.repository.objectLinks.ObjectLinksRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.saved.SAVED_CAROUSEL_ID
import com.example.garden.repository.skipMarks.SkipMarks
import com.example.garden.repository.skipMarks.SkipMarksRepository
import com.example.garden.repository.uiRepository.UiRepository
import com.example.garden.repository.webObjects.WebObjectsUpdater
import com.example.garden.ui.utils.toLayerCreateCardPage
import com.example.garden.utils.isAutoLinked
import com.example.garden.utils.isLocalId
import com.example.garden.utils.manualExternalId
import com.example.garden.utils.toLongId
import com.example.garden.utils.webArtistCard
import com.example.garden.utils.withChaptersProgress
import com.example.garden.utils.withEpisodesProgress
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CarouselState {
    data object Success : CarouselState
    data object Loading : CarouselState
    data class Error(val message: String) : CarouselState
}

class MainViewModel(
    private val repository: ObjectRepository,
    private val uiRepository: UiRepository,
    private val objectLinksRepository: ObjectLinksRepository,
    private val matchingRepository: MatchingRepository,
    private val historyRepository: HistoryRepository,
    private val webObjectsUpdater: WebObjectsUpdater,
    private val downloadRepository: DownloadRepository,
    private val skipMarksRepository: SkipMarksRepository,
    /** Работа, которая не должна прерваться вместе с экраном: сопоставление, история, обновление списков */
    private val applicationScope: CoroutineScope
) : ViewModel() {
    private val _carouselStates = MutableStateFlow<Map<String, CarouselState>>(emptyMap())
    val carouselStates: StateFlow<Map<String, CarouselState>> = _carouselStates.asStateFlow()

    private val pagingFlowsCache =
        ConcurrentHashMap<PageType, Flow<PagingData<ObjectWithChilds2>>>()

    fun getPagePagingObjects(page: PageType): Flow<PagingData<ObjectWithChilds2>> {
        return pagingFlowsCache.getOrPut(page) {
            uiRepository.getPagePagingObjects(page, viewModelScope)
                .cachedIn(viewModelScope)
        }
    }

    private val unspecifiedPagingFlowCache =
        ConcurrentHashMap<Int, Flow<PagingData<ObjectData.Card>>>()

    fun getUnspecifiedPageObjects(): Flow<PagingData<ObjectData.Card>> {
        return unspecifiedPagingFlowCache.getOrPut(0) {
            repository.getUnspecifiedPageObjects()
                .cachedIn(viewModelScope)
        }
    }

    fun insertSavedCarousel() {
        viewModelScope.launch {
            repository.insertSavedCarousel(
                ObjectEntity(
                    id = 1L,
                    parentId = null,
                    position = 0,
                    elementType = ElementType.Carousel,
                    source = EntitySourceType.Local,
                    link = LinkData.None,
                    isUserCreated = false,
                    name = "Saved",
                    info = ObjectData.Carousel(
                        id = "${EntitySourceType.Local.name}_1",
                        childsShowName = true,
                        childsShowAuthor = true,
                        maxLines = null,
                        objectsInOneLine = 1,
                        layoutType = LayoutType.CAROUSEL_FROM_FLAT_GRID,
                        carouselCollectionType = CollectionType.None,
                    ),
                    page = PageType.Unspecified
                )
            )
        }
    }

    suspend fun updateAnimeCardLastVoiceName(id: Long, lastVoiceName: String) {
        repository.updateInfo(id) { (it as? ObjectData.Card.Anime)?.copy(lastVoiceName = lastVoiceName) }
    }

    fun updateMangaCardChaptersProgress(id: Long, chapters: List<ChapterInfo>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateInfo(id) { (it as? ObjectData.Card.Manga)?.withChaptersProgress(chapters) }
        }
    }

    fun updateMangaCardLastTranslation(id: Long, translation: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateInfo(id) { (it as? ObjectData.Card.Manga)?.copy(lastTranslation = translation) }
        }
    }

    suspend fun getCardByAniLibriaCardId(anilibriaCardId: Long): ObjectData.Card.Anime? {
        val obj = repository.getCardByAniLibriaCardId(anilibriaCardId)
        return obj?.info?.injectLocalObjectEntityData(obj) as? ObjectData.Card.Anime
    }

    suspend fun getCardByMangaDexCardId(mangaDexCardId: String): ObjectData.Card.Manga? {
        val obj = repository.getCardByMangaDexCardId(mangaDexCardId)
        return obj?.info?.injectLocalObjectEntityData(obj) as? ObjectData.Card.Manga
    }

    suspend fun updateAnimeCardEpisodesProgress(id: Long, newEpList: List<EpisodeInfo>) {
        repository.updateInfo(id) { (it as? ObjectData.Card.Anime)?.withEpisodesProgress(newEpList) }
    }

    /** Страницу карточки открыли */
    fun registerOpen(card: ObjectData.Card) {
        applicationScope.launch {
            historyRepository.registerOpen(card)
            webObjectsUpdater.onHistoryChanged()
            if (card is ObjectData.Card.Artist) webObjectsUpdater.update(CollectionType.ArtistsForYou)
        }
    }

    /** «Это не тот»: разорвать автоматическую связь карточки с источником */
    fun rejectMatch(card: ObjectData.Card) {
        if (!card.isAutoLinked) return
        applicationScope.launch {
            // в карусели может лежать ссылка на карточку, а связь хранится у оригинала
            val original = repository.getRootObjectById(card.id.toLongId()) ?: return@launch
            matchingRepository.rejectMatch(original.id.toLongId())
        }
    }

    /** Полная проверка карточки при открытии её страницы */
    fun matchCard(card: ObjectData.Card) {
        if (card.id.isLocalId() && card.externalId == null) {
            applicationScope.launch { matchingRepository.match(card.id.toLongId()) }
        }
    }

    /** Локальная карточка артиста, если она есть, иначе то, что известно из автора трека */
    suspend fun getArtistCard(artist: ArtistRef): ObjectData.Card.Artist =
        repository.findArtist(artist) ?: webArtistCard(artist.musicBrainzId, artist.name)

    suspend fun getCardByExternalId(externalId: String, elementType: ElementType): ObjectData.Card? =
        repository.getByExternalId(externalId, elementType)
            ?.let { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card }

    fun removeFromCollection(collectionType: CollectionType, card: ObjectData.Card) {
        applicationScope.launch { webObjectsUpdater.removeFromCollection(collectionType, card) }
    }

    /** Собрать системный список заново */
    fun updateCollection(collectionType: CollectionType) {
        applicationScope.launch { webObjectsUpdater.refresh(collectionType) }
    }

    /** Потянули главную страницу вниз: собрать системные списки заново и дождаться их */
    suspend fun refreshCollections() = webObjectsUpdater.refreshAll()

    /** Что пропускать в серии: таймкоды AniLibria или найденные в файле */
    fun getSkipMarks(link: LinkData): Flow<SkipMarks?> = skipMarksRepository.getMarks(link)

    fun observeByExternalId(externalId: String, elementType: ElementType): Flow<ObjectEntity?> =
        repository.observeByExternalId(externalId, elementType)

    /** Избранное изменилось: здесь или в аккаунте AniLibria */
    fun onFavouritesChanged() {
        applicationScope.launch { webObjectsUpdater.update(CollectionType.Favourites) }
    }

    suspend fun updateFavourite(id: Long, newValue: Boolean) {
        val obj = repository.getById(id) ?: return
        repository.justUpsertObject(
            obj.copy(
                info = obj.info.copyWithFavourite(newValue)
            )
        )
        onFavouritesChanged()
    }

    suspend fun updateCardsPositions(cards: List<ObjectData.Card>) =
        repository.updateCardsPositions(cards)

    suspend fun updateCarouselsPosition(carousels: List<ObjectData.Carousel>) =
        repository.updateCarouselsPosition(carousels)

    fun getCardsByParentId(parentId: Long): Flow<List<ObjectEntity>> =
        repository.getCardsByParentId(parentId)

    fun getCarouselsByPage(page: PageType): Flow<List<ObjectEntity>> =
        repository.getCarouselsByPage(page)

    suspend fun getRootObjectById(id: Long): ObjectData? = repository.getRootObjectById(id)

    /** Редактор карточки, которая остаётся там же, где лежала. null: карточки больше нет */
    suspend fun getEditPage(cardId: Long): Layer.CreateCardPage? {
        val card = repository.getRootObjectById(cardId) as? ObjectData.Card ?: return null
        val parentId = repository.getRawById(card.id.toLongId())?.parentId ?: SAVED_CAROUSEL_ID
        return card.toLayerCreateCardPage(parentId = parentId, carouselType = CarouselType.All)
    }

    suspend fun saveObject(data: ObjectData, page: PageType, parentId: Long?): Long {
        val objPosition = repository.getById(data.id.toLongId())?.position

        val maxPosition = repository.getMaxChildPosition(parentId)

        val newData = if (data.position != -1) data.copyWithPosition(
            position = objPosition ?: data.position
        ) else data.copyWithPosition(
            position = maxPosition?.plus(1) ?: 0
        )

        val oldManualId = (repository.getRawById(data.id.toLongId())?.info as? ObjectData.Card)?.manualExternalId

        val id = repository.saveObject(newData, page, parentId)
        onObjectSaved(id, isManualLinkRemoved = oldManualId != null)
        return id
    }

    private fun onObjectSaved(id: Long, isManualLinkRemoved: Boolean) {
        applicationScope.launch {
            val saved = repository.getRawById(id) ?: return@launch
            (saved.info as? ObjectData.Carousel)?.let { carousel ->
                webObjectsUpdater.onCarouselSaved(carousel)
                return@launch
            }
            val externalId = saved.externalId
            when {
                saved.link is LinkData.Insert || saved.info !is ObjectData.Card -> return@launch
                externalId != null -> {
                    webObjectsUpdater.linkLocal(externalId, saved.elementType, id)
                    historyRepository.onLinked(id, externalId)
                }
                // ручную связь убрали: ищем пару сами
                isManualLinkRemoved -> matchingRepository.match(id)
            }
        }
    }

    suspend fun insertObjectWithLinkInsert(parentId: Long, targetId: Long) {
        val obj = repository.getById(targetId) ?: return
        when (obj.info) {
            is ObjectData.Card.Anime -> {
                saveObject(
                    data = ObjectData.Card.Anime(
                        id = "0L",
                        position = -1,
                        name = obj.info.name,
                        image = obj.info.image,
                        link = LinkData.Insert(targetId),
                        anilibriaCardId = obj.info.anilibriaCardId
                    ),
                    page = PageType.Home,
                    parentId = parentId
                )
            }

            is ObjectData.Card.Music -> {
                saveObject(
                    data = ObjectData.Card.Music(
                        id = "0L",
                        position = -1,
                        name = obj.info.name,
                        image = obj.info.image,
                        link = LinkData.Insert(targetId)
                    ),
                    page = PageType.Home,
                    parentId = parentId
                )
            }

            is ObjectData.Card.Manga -> {
                saveObject(
                    data = ObjectData.Card.Manga(
                        id = "0L",
                        position = -1,
                        name = obj.info.name,
                        image = obj.info.image,
                        link = LinkData.Insert(targetId)
                    ),
                    page = PageType.Home,
                    parentId = parentId
                )
            }

            is ObjectData.Card.Playlist -> {
                saveObject(
                    data = ObjectData.Card.Playlist(
                        id = "0L",
                        position = -1,
                        name = obj.info.name,
                        image = obj.info.image,
                        link = LinkData.Insert(targetId),
                        playListType = obj.info.playListType
                    ),
                    page = PageType.Home,
                    parentId = parentId
                )
            }

            is ObjectData.Card.Artist -> {
                saveObject(
                    data = ObjectData.Card.Artist(
                        id = "0L",
                        position = -1,
                        name = obj.info.name,
                        image = obj.info.image,
                        link = LinkData.Insert(targetId),
                        artistType = obj.info.artistType
                    ),
                    page = PageType.Home,
                    parentId = parentId
                )
            }

            is ObjectData.Card.Album -> {
                saveObject(
                    data = ObjectData.Card.Album(
                        id = "0L",
                        position = -1,
                        name = obj.info.name,
                        image = obj.info.image,
                        link = LinkData.Insert(targetId)
                    ),
                    page = PageType.Home,
                    parentId = parentId
                )
            }

            is ObjectData.Carousel -> {}
        }
    }

    fun getObjectByIdAsFlow(id: Long): Flow<ObjectEntity?> = repository.getByIdAsFlow(id)

    suspend fun deleteObjectById(id: Long) {
        val obj = repository.getById(id) ?: return
        objectLinksRepository.removeOldTargetLinks(id)
        repository.deleteObject(
            id = obj.id,
            parentId = obj.parentId,
            position = obj.position,
            author = if (obj.info is ObjectData.Card.Artist) obj.name else null
        )
        applicationScope.launch {
            historyRepository.onLocalDeleted(id)
            webObjectsUpdater.onLocalDeleted(id)
            downloadRepository.cleanUp()
        }
    }
}