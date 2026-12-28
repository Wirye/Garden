package com.example.garden.repository.webObjects

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.filter
import androidx.paging.map
import com.example.garden.database.dao.WebObjectDataDao
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.toCard
import com.example.garden.utils.withCoverFallback
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class WebObjectsRepositoryImpl(
    private val dao: WebObjectDataDao
) : WebObjectsRepository {
    override fun getSystemCollections(): Flow<Map<CollectionType, List<ObjectData.Card>>> =
        dao.getByCollectionTypes(CollectionType.system).map { list ->
            list.groupBy(
                keySelector = { it.web.collectionType },
                valueTransform = { row -> row.toCard()?.withCoverFallback() }
            ).mapValues { (_, cards) -> cards.filterNotNull().distinctBy { it.id } }
        }.distinctUntilChanged()

    override fun getCollectionPaging(
        collectionType: CollectionType,
        elementTypes: List<ElementType>
    ): Flow<PagingData<ObjectData.Card>> = Pager(
        config = PagingConfig(pageSize = 30, enablePlaceholders = false, prefetchDistance = 10),
        pagingSourceFactory = { dao.getPaging(collectionType, elementTypes) }
    ).flow.map { pagingData ->
        pagingData
            .filter { it.toCard() != null }
            .map { requireNotNull(it.toCard()).withCoverFallback() }
    }
}
