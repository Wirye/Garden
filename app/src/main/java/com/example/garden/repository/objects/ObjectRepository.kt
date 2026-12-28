package com.example.garden.repository.objects

import androidx.paging.PagingData
import com.example.garden.database.ObjectWithChilds2
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.PageType
import com.example.garden.musicplayer.ArtistRef
import kotlinx.coroutines.flow.Flow

interface ObjectRepository {
    fun getPagePaging(page: PageType): Flow<PagingData<ObjectData.Carousel>>
    fun getUnspecifiedPageObjects(): Flow<PagingData<ObjectData.Card>>
    fun getPagePagingObjects(page: PageType): Flow<PagingData<ObjectWithChilds2>>
    fun getCarouselChildrenPaging(parentId: Long): Flow<PagingData<ObjectData.Card>>
    fun getCardsPaging(elementType: ElementType): Flow<PagingData<ObjectData.Card>>
    suspend fun saveObject(data: ObjectData, page: PageType, parentId: Long? = null, isUserCreated: Boolean = true): Long
    suspend fun insertSavedCarousel(entity: ObjectEntity)
    suspend fun saveCarouselWithChilds(carousel: ObjectData.Carousel, page: PageType, isUserCreated: Boolean = true): Long
    suspend fun getRootObjectById(id: Long): ObjectData?
    suspend fun getMaxChildPosition(parentId: Long?) : Int?
    suspend fun deleteObject(id: Long, parentId: Long?, position: Int, author: String? = null)
    suspend fun getById(id: Long) : ObjectEntity?
    /** Сама строка, без подстановки оригинала: для изменения через [justUpsertObject] */
    suspend fun getRawById(id: Long) : ObjectEntity?
    fun getByIdAsFlow(id: Long) : Flow<ObjectEntity?>
    suspend fun updateCardsPositions(cards: List<ObjectData.Card>)
    suspend fun updateCarouselsPosition(carousels: List<ObjectData.Carousel>)
    fun searchCards(query: String, allowedTypes: List<ElementType>): Flow<PagingData<ObjectEntity>>
    fun globalSearch(query: String): Flow<List<ObjectEntity>>
    fun getCardsByParentId(parentId: Long) : Flow<List<ObjectEntity>>
    fun getCarouselsByPage(page: PageType): Flow<List<ObjectEntity>>
    suspend fun justUpsertObject(entity: ObjectEntity): Long
    /** Изменить данные карточки, не потеряв того, что в это же время записал кто-то другой. null: ничего не менять */
    suspend fun updateInfo(id: Long, update: (ObjectData) -> ObjectData?)
    fun observeByExternalId(externalId: String, elementType: ElementType): Flow<ObjectEntity?>
    /** Имя типа карточки или null, если карточки больше нет */
    fun observeElementType(id: Long): Flow<String?>
    suspend fun getCardByAniLibriaCardId(anilibriaCardId: Long): ObjectEntity?
    suspend fun getCardByMangaDexCardId(mangaDexCardId: String): ObjectEntity?
    suspend fun getByExternalId(externalId: String, elementType: ElementType): ObjectEntity?
    suspend fun getByExternalIds(externalIds: List<String>, elementType: ElementType): List<ObjectEntity>
    /** Порядок такой же, как в [ids]; удалённых карточек в ответе нет */
    suspend fun getCardsByIds(ids: List<Long>): List<ObjectData.Card>
    /** Карточки, у которых среди авторов есть артист с таким MBID или именем */
    suspend fun getCardsByArtist(artist: ArtistRef, elementType: ElementType): List<ObjectData.Card>
    suspend fun getCardsByElementType(elementType: ElementType): List<ObjectData.Card>
    suspend fun findArtist(artist: ArtistRef): ObjectData.Card.Artist?
}
