package com.example.garden.repository.objects

import androidx.paging.PagingData
import com.example.garden.database.ObjectWithChilds2
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.PageType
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
    fun getByIdAsFlow(id: Long) : Flow<ObjectEntity?>
    suspend fun updateCardsPositions(cards: List<ObjectData.Card>)
    suspend fun updateCarouselsPosition(carousels: List<ObjectData.Carousel>)
    fun searchCards(query: String, allowedTypes: List<ElementType>): Flow<PagingData<ObjectEntity>>
    fun globalSearch(query: String): Flow<List<ObjectEntity>>
    fun getCardsByParentId(parentId: Long) : Flow<List<ObjectEntity>>
    fun getCarouselsByPage(page: PageType): Flow<List<ObjectEntity>>
    suspend fun justUpsertObject(entity: ObjectEntity): Long
    suspend fun getCardByAniLibriaCardId(anilibriaCardId: Long): ObjectEntity?
    suspend fun getCardByMangaDexCardId(mangaDexCardId: String): ObjectEntity?
}
