package com.example.garden.repository.objects

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.filter
import androidx.paging.map
import androidx.room.withTransaction
import com.example.garden.database.AppDatabase
import com.example.garden.database.ObjectWithChilds2
import com.example.garden.database.dao.ObjectDataDao
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.PageType
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.artistRefs
import com.example.garden.musicplayer.format
import com.example.garden.musicplayer.formatArtistRef
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.repository.uiRepository.MAX_CARDS_IN_CAROUSEL
import com.example.garden.utils.getArtistType
import com.example.garden.utils.manualExternalId
import com.example.garden.utils.matching.matchesAny
import com.example.garden.utils.toLongId
import com.example.garden.utils.withCoverFallback
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** SQLite ограничивает число параметров в одном запросе */
private const val MAX_SQL_VARIABLES = 500

class ObjectRepositoryImpl(
    private val db: AppDatabase,
    private val dao: ObjectDataDao
) : ObjectRepository {

    override fun getPagePaging(page: PageType): Flow<PagingData<ObjectData.Carousel>> {
        return Pager(
            config = PagingConfig(pageSize = 16, enablePlaceholders = false, prefetchDistance = 5),
            pagingSourceFactory = { dao.getPagingObjectsByPage(page) }
        ).flow.map { pagingData ->
            pagingData
                .filter { it.info is ObjectData.Carousel }
                .map {
                    it.info.injectLocalObjectEntityData(
                        it
                    ) as ObjectData.Carousel
                }
        }
    }

    override fun getUnspecifiedPageObjects(): Flow<PagingData<ObjectData.Card>> {
        return Pager(
            config = PagingConfig(pageSize = 50, enablePlaceholders = false, prefetchDistance = 10),
            pagingSourceFactory = { dao.getUnspecifiedPageObjects() }
        ).flow.map { pagingData ->
            pagingData.map { it.info.injectLocalObjectEntityData(it) }
                .filter { it is ObjectData.Card }.map { it as ObjectData.Card }
        }
    }

    override fun getPagePagingObjects(page: PageType): Flow<PagingData<ObjectWithChilds2>> {
        return Pager(
            config = PagingConfig(
                pageSize = 16,
                prefetchDistance = 3,
                maxSize = 24,
                enablePlaceholders = false
            ),
            pagingSourceFactory = { dao.getRootObjectsWithChildren(page) }
        ).flow
            .map { pagingData ->
                pagingData
                    .filter { it.parent.info is ObjectData.Carousel }
                    .map {
                        ObjectWithChilds2(
                            parent = it.parent.info.injectLocalObjectEntityData(
                                it.parent
                            ) as ObjectData.Carousel,
                            childs = it.childs
                                .filter { child -> child.info is ObjectData.Card }
                                .take(MAX_CARDS_IN_CAROUSEL)
                                .map { child ->
                                    (child.info.injectLocalObjectEntityData(
                                        child
                                    ) as ObjectData.Card).withCoverFallback()
                                }
                        )
                    }
            }
    }

    override fun getCarouselChildrenPaging(parentId: Long): Flow<PagingData<ObjectData.Card>> {
        return Pager(
            config = PagingConfig(pageSize = 10, enablePlaceholders = false, prefetchDistance = 3),
            pagingSourceFactory = { dao.getChildrenPagingByParentId(parentId) }
        ).flow.map { pagingData ->
            pagingData
                .filter { it.info is ObjectData.Card }
                .map {
                    (it.info.injectLocalObjectEntityData(
                        it
                    ) as ObjectData.Card).withCoverFallback()
                }
        }
    }

    override fun getCardsPaging(elementType: ElementType): Flow<PagingData<ObjectData.Card>> {
        return Pager(
            config = PagingConfig(pageSize = 20, enablePlaceholders = false, prefetchDistance = 6),
            pagingSourceFactory = { dao.getPagingObjectsByElementType(elementType) }
        ).flow.map { pagingData ->
            pagingData
                .filter { it.info is ObjectData.Card }
                .map {
                    (it.info.injectLocalObjectEntityData(
                        it
                    ) as ObjectData.Card).withCoverFallback()
                }
        }
    }

    override fun searchCards(
        query: String,
        allowedTypes: List<ElementType>
    ): Flow<PagingData<ObjectEntity>> {
        val cleanQuery = query.trim()
        val typeNames = allowedTypes.map { it.name }
        return Pager(
            config = PagingConfig(pageSize = 20, enablePlaceholders = false, prefetchDistance = 6),
            pagingSourceFactory = {
                if (cleanQuery.isEmpty()) {
                    dao.getAllCardsPaging(typeNames)
                } else {
                    dao.searchCardsFts(cleanQuery, typeNames)
                }
            }
        ).flow
    }

    override fun globalSearch(query: String): Flow<List<ObjectEntity>> = dao.globalSearch(query)

    override fun getCardsByParentId(parentId: Long): Flow<List<ObjectEntity>> =
        dao.getCardsByParentId(parentId)

    override fun getCarouselsByPage(page: PageType): Flow<List<ObjectEntity>> =
        dao.getCarouselsByPage(page)

    /** Подходит только для изменения параметров у УЖЕ СУЩЕСТВУЮЩЕГО объекта **/
    override suspend fun justUpsertObject(entity: ObjectEntity): Long = dao.justUpsertObject(entity)

    override suspend fun updateInfo(id: Long, update: (ObjectData) -> ObjectData?): Unit = db.withTransaction {
        val entity = dao.getRawObjectById(id) ?: return@withTransaction
        val info = update(entity.info) ?: return@withTransaction
        dao.justUpsertObject(entity.copy(info = info))
    }

    override fun observeByExternalId(externalId: String, elementType: ElementType): Flow<ObjectEntity?> =
        dao.observeByExternalId(externalId, elementType)

    override fun observeElementType(id: Long): Flow<String?> = dao.observeElementType(id)

    override suspend fun saveObject(
        data: ObjectData,
        page: PageType,
        parentId: Long?,
        isUserCreated: Boolean
    ): Long = db.withTransaction {
        val elementType = resolveElementType(data)

        suspend fun processAuthor(author: String, card: ObjectData.Card): String {
            val ref = parseArtistRef(author)
            if (ref.name.isEmpty()) return ""

            val existing = ref.musicBrainzId?.let { dao.getByExternalId(it, ElementType.ArtistCard) }
                ?: dao.isAuthorExist(ref.name)?.let { dao.getObjectById(it) }
            if (existing != null) {
                return formatArtistRef(existing.name, ref.musicBrainzId ?: existing.externalId)
            }

            val maxPosition = getMaxChildPosition(1L) ?: -1
            val artistType = card.getArtistType()

            if (artistType != null) {
                dao.upsertObject(
                    entity = ObjectEntity(
                        parentId = 1L,
                        page = PageType.Unspecified,
                        position = maxPosition + 1,
                        source = EntitySourceType.Local,
                        link = LinkData.Self,
                        isUserCreated = true,
                        name = ref.name,
                        elementType = ElementType.ArtistCard,
                        externalId = ref.musicBrainzId,
                        info = ObjectData.Card.Artist(
                            name = ref.name,
                            image = ImageData.Url(""),
                            artistType = artistType
                        )
                    )
                )
            }
            return ref.format()
        }

        val withAuthors = when (data) {
            is ObjectData.Card.Music, is ObjectData.Card.Album -> {
                val updatedAuthors = data.authorsOrEmpty()
                    .map { processAuthor(it, data) }
                    .filter { it.isNotEmpty() }

                if (updatedAuthors.isNotEmpty()) data.copyWithAuthors(updatedAuthors) else data
            }

            is ObjectData.Card -> {
                if (data.author.isNotBlank()) {
                    data.copyWithAuthors(listOf(processAuthor(data.author, data)))
                } else {
                    data
                }
            }

            else -> data
        }

        // Строка собирается заново, поэтому всё, чего нет в редакторе, переносится из старой
        val old = existingId(data)?.let { dao.getRawObjectById(it) }
        val merged = if (old != null) withAuthors.copyWithFavourite(old.info.favourite) else withAuthors

        val manualId = (merged as? ObjectData.Card)?.manualExternalId
        val oldManualId = (old?.info as? ObjectData.Card)?.manualExternalId
        val externalId = when {
            manualId != null -> manualId
            oldManualId != null -> null // ручную связь убрали: сопоставление начнётся заново
            else -> old?.externalId
        }

        val newData = merged.withFieldsOf(old?.info, isLinkChanged = externalId != old?.externalId)

        val entity = ObjectEntity(
            id = newData.id.toLongId(),
            parentId = parentId,
            page = page,
            position = newData.position,
            elementType = elementType,
            link = newData.link ?: LinkData.None,
            info = newData,
            isUserCreated = isUserCreated,
            name = newData.name,
            externalId = externalId,
            // id, который пользователь выбрал сам, больше не «не тот»
            dontMatchExternalIds = old?.dontMatchExternalIds.orEmpty() - setOfNotNull(manualId),
            source = EntitySourceType.Local
        )

        val savedId = dao.upsertObject(entity)
        if (savedId > 0L) savedId else entity.id
    }

    /** Поля, которых в редакторе нет: длительность трека, тип и год альбома. С новой связью они устаревают. */
    private fun ObjectData.withFieldsOf(old: ObjectData?, isLinkChanged: Boolean): ObjectData = when {
        this is ObjectData.Card.Music && old is ObjectData.Card.Music -> {
            val isSameSource = song == old.song || (old.song !is LinkData.Device && !isLinkChanged)
            if (isSameSource) copy(
                durationMs = durationMs ?: old.durationMs,
                sourceLink = sourceLink ?: old.sourceLink
            ) else this
        }

        this is ObjectData.Card.Album && old is ObjectData.Card.Album && !isLinkChanged -> copy(
            albumType = albumType ?: old.albumType,
            year = year ?: old.year,
            isSingle = isSingle || old.isSingle
        )

        else -> this
    }

    private fun existingId(data: ObjectData): Long? = data.id.toLongId().takeIf { it > 0L }

    private fun ObjectData.authorsOrEmpty(): List<String> = when (this) {
        is ObjectData.Card.Music -> authors
        is ObjectData.Card.Album -> authors.ifEmpty { listOf(author) }
        else -> emptyList()
    }

    override suspend fun insertSavedCarousel(entity: ObjectEntity) {
        dao.justUpsertObject(entity)
    }

    override suspend fun deleteObject(id: Long, parentId: Long?, position: Int, author: String?) =
        dao.deleteObject(id, parentId, position, author)

    override suspend fun getRootObjectById(id: Long): ObjectData? {
        var currentId: Long? = id
        val visitedIds = mutableSetOf<Long>()

        while (currentId != null) {
            if (!visitedIds.add(currentId)) break

            val entity = dao.getObjectById(currentId) ?: break

            when (val link = entity.link) {
                is LinkData.Insert -> {
                    currentId = link.targetId
                }

                else -> {
                    return entity.info.injectLocalObjectEntityData(
                        entity = entity
                    )
                }
            }
        }

        return null
    }

    override suspend fun getCardByAniLibriaCardId(anilibriaCardId: Long): ObjectEntity? = dao.getCardByAniLibriaCardId(anilibriaCardId)

    override suspend fun getCardByMangaDexCardId(mangaDexCardId: String): ObjectEntity? = dao.getCardByMangaDexCardId(mangaDexCardId)

    override suspend fun updateCardsPositions(cards: List<ObjectData.Card>) {
        db.withTransaction {
            cards.forEach { card ->
                dao.updatePosition(id = card.id.toLongId(), newPosition = card.position)
            }
        }
    }

    override suspend fun updateCarouselsPosition(carousels: List<ObjectData.Carousel>) {
        db.withTransaction {
            carousels.forEach { carousel ->
                dao.updatePosition(id = carousel.id.toLongId(), newPosition = carousel.position)
            }
        }
    }

    override suspend fun getById(id: Long): ObjectEntity? = dao.getObjectById(id)
    override suspend fun getRawById(id: Long): ObjectEntity? = dao.getRawObjectById(id)
    override fun getByIdAsFlow(id: Long): Flow<ObjectEntity?> = dao.getObjectByIdAsFlow(id)

    override suspend fun saveCarouselWithChilds(
        carousel: ObjectData.Carousel,
        page: PageType,
        isUserCreated: Boolean
    ): Long {
        val carouselId = saveObject(carousel, page, parentId = null, isUserCreated = isUserCreated)
        return carouselId
    }

    private fun resolveElementType(data: ObjectData): ElementType {
        return when (data) {
            is ObjectData.Carousel -> ElementType.Carousel
            is ObjectData.Card.Anime -> ElementType.AnimeCard
            is ObjectData.Card.Manga -> ElementType.MangaCard
            is ObjectData.Card.Music -> ElementType.MusicCard
            is ObjectData.Card.Playlist -> ElementType.PlaylistCard
            is ObjectData.Card.Album -> ElementType.AlbumCard
            is ObjectData.Card.Artist -> ElementType.ArtistCard
        }
    }

    override suspend fun getMaxChildPosition(parentId: Long?): Int? =
        dao.getMaxChildPosition(parentId)

    override suspend fun getByExternalId(externalId: String, elementType: ElementType): ObjectEntity? =
        dao.getByExternalId(externalId, elementType)

    override suspend fun getByExternalIds(externalIds: List<String>, elementType: ElementType): List<ObjectEntity> =
        externalIds.distinct().chunked(MAX_SQL_VARIABLES).flatMap { dao.getByExternalIds(it, elementType) }

    override suspend fun getCardsByIds(ids: List<Long>): List<ObjectData.Card> {
        val cards = ids.distinct().chunked(MAX_SQL_VARIABLES)
            .flatMap { dao.getByIds(it) }
            .associate { it.id to it.toCard() }
        return ids.mapNotNull { cards[it] }
    }

    override suspend fun getCardsByArtist(artist: ArtistRef, elementType: ElementType): List<ObjectData.Card> =
        dao.getOriginalsMentioning(artist.name, artist.musicBrainzId, elementType)
            .mapNotNull { it.toCard() }
            .filter { card ->
                card.artistRefs().any { ref ->
                    (artist.musicBrainzId != null && ref.musicBrainzId == artist.musicBrainzId) ||
                            ref.name.matchesAny(listOf(artist.name))
                }
            }

    override suspend fun getCardsByElementType(elementType: ElementType): List<ObjectData.Card> =
        dao.getOriginalsByElementType(elementType).mapNotNull { it.toCard() }

    override suspend fun findArtist(artist: ArtistRef): ObjectData.Card.Artist? {
        val entity = artist.musicBrainzId?.let { dao.getByExternalId(it, ElementType.ArtistCard) }
            ?: dao.getOriginalsByName(artist.name, ElementType.ArtistCard).firstOrNull()
        return entity?.toCard() as? ObjectData.Card.Artist
    }

    private fun ObjectEntity.toCard(): ObjectData.Card? =
        (info.injectLocalObjectEntityData(this) as? ObjectData.Card)?.withCoverFallback()
}