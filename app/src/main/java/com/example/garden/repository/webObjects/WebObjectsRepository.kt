package com.example.garden.repository.webObjects

import androidx.paging.PagingData
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ObjectData
import kotlinx.coroutines.flow.Flow

/** Только чтение списков. Меняет их WebObjectsUpdater. */
interface WebObjectsRepository {
    /** Содержимое системных каруселей; вместо веб-версий стоят локальные, если они есть */
    fun getSystemCollections(): Flow<Map<CollectionType, List<ObjectData.Card>>>
    fun getCollectionPaging(
        collectionType: CollectionType,
        elementTypes: List<ElementType>
    ): Flow<PagingData<ObjectData.Card>>
}
