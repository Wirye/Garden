package com.example.garden.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.WebObjectEntity
import com.example.garden.database.entities.WebObjectWithLocal
import kotlinx.coroutines.flow.Flow
import androidx.room.Update

/** Подмена веб-версии на локальную делается прямо в запросе. Меняет таблицу только WebObjectsUpdater. */
@Dao
interface WebObjectDataDao {
    @Query(
        """
        SELECT w.*,
            l.id AS local_id,
            l.parentId AS local_parentId,
            l.source AS local_source,
            l.page AS local_page,
            l.position AS local_position,
            l.elementType AS local_elementType,
            l.link AS local_link,
            l.isUserCreated AS local_isUserCreated,
            l.name AS local_name,
            l.externalId AS local_externalId,
            l.dontMatchExternalIds AS local_dontMatchExternalIds,
            l.info AS local_info
        FROM webObjectData AS w
        LEFT JOIN objectData AS l ON l.id = COALESCE(
            (SELECT a.id FROM objectData AS a
             WHERE a.id = w.localId AND a.elementType = w.elementType AND a.link NOT LIKE 'insert:%'),
            (SELECT b.id FROM objectData AS b
             WHERE b.externalId = w.externalId AND b.elementType = w.elementType AND b.link NOT LIKE 'insert:%' LIMIT 1)
        )
        WHERE w.collectionType IN (:collectionTypes)
        ORDER BY w.collectionType, w.position ASC
    """
    )
    fun getByCollectionTypes(collectionTypes: List<CollectionType>): Flow<List<WebObjectWithLocal>>

    @Query(
        """
        SELECT w.*,
            l.id AS local_id,
            l.parentId AS local_parentId,
            l.source AS local_source,
            l.page AS local_page,
            l.position AS local_position,
            l.elementType AS local_elementType,
            l.link AS local_link,
            l.isUserCreated AS local_isUserCreated,
            l.name AS local_name,
            l.externalId AS local_externalId,
            l.dontMatchExternalIds AS local_dontMatchExternalIds,
            l.info AS local_info
        FROM webObjectData AS w
        LEFT JOIN objectData AS l ON l.id = COALESCE(
            (SELECT a.id FROM objectData AS a
             WHERE a.id = w.localId AND a.elementType = w.elementType AND a.link NOT LIKE 'insert:%'),
            (SELECT b.id FROM objectData AS b
             WHERE b.externalId = w.externalId AND b.elementType = w.elementType AND b.link NOT LIKE 'insert:%' LIMIT 1)
        )
        WHERE w.collectionType = :collectionType AND w.elementType IN (:elementTypes)
        ORDER BY w.position ASC
    """
    )
    fun getPaging(
        collectionType: CollectionType,
        elementTypes: List<ElementType>
    ): PagingSource<Int, WebObjectWithLocal>

    @Query(
        """
        SELECT w.*,
            l.id AS local_id,
            l.parentId AS local_parentId,
            l.source AS local_source,
            l.page AS local_page,
            l.position AS local_position,
            l.elementType AS local_elementType,
            l.link AS local_link,
            l.isUserCreated AS local_isUserCreated,
            l.name AS local_name,
            l.externalId AS local_externalId,
            l.dontMatchExternalIds AS local_dontMatchExternalIds,
            l.info AS local_info
        FROM webObjectData AS w
        LEFT JOIN objectData AS l ON l.id = COALESCE(
            (SELECT a.id FROM objectData AS a
             WHERE a.id = w.localId AND a.elementType = w.elementType AND a.link NOT LIKE 'insert:%'),
            (SELECT b.id FROM objectData AS b
             WHERE b.externalId = w.externalId AND b.elementType = w.elementType AND b.link NOT LIKE 'insert:%' LIMIT 1)
        )
        WHERE w.collectionType = :collectionType
        ORDER BY w.position ASC
    """
    )
    suspend fun getAllWithLocal(collectionType: CollectionType): List<WebObjectWithLocal>

    @Query("SELECT * FROM webObjectData WHERE collectionType = :collectionType ORDER BY position ASC")
    suspend fun getAll(collectionType: CollectionType): List<WebObjectEntity>

    @Query("SELECT id FROM webObjectData WHERE collectionType = :collectionType ORDER BY position ASC")
    suspend fun getIds(collectionType: CollectionType): List<Long>

    @Query("SELECT MAX(position) FROM webObjectData WHERE collectionType = :collectionType")
    suspend fun getMaxPosition(collectionType: CollectionType): Int?

    @Insert
    suspend fun insertAll(entities: List<WebObjectEntity>): List<Long>

    @Query("DELETE FROM webObjectData WHERE collectionType = :collectionType")
    suspend fun deleteByCollectionType(collectionType: CollectionType)

    @Transaction
    suspend fun replace(collectionType: CollectionType, entities: List<WebObjectEntity>): List<Long> {
        deleteByCollectionType(collectionType)
        return insertAll(entities)
    }

    @Query("UPDATE webObjectData SET position = position + :offset WHERE collectionType = :collectionType AND position >= :from")
    suspend fun shiftPositions(collectionType: CollectionType, from: Int, offset: Int)

    @Update
    suspend fun update(entities: List<WebObjectEntity>)

    @Query("UPDATE webObjectData SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: Long, position: Int)

    @Query("UPDATE webObjectData SET localId = :localId WHERE externalId = :externalId AND elementType = :elementType")
    suspend fun linkLocal(externalId: String, elementType: ElementType, localId: Long)

    /** Связь оказалась неверной: строка снова показывает веб-версию */
    @Query("UPDATE webObjectData SET localId = NULL WHERE localId = :localId AND externalId = :externalId")
    suspend fun unlinkLocal(localId: Long, externalId: String)

    /** Удалена локальная карточка, у которой не было веб-версии */
    @Query("DELETE FROM webObjectData WHERE localId = :localId AND externalId IS NULL")
    suspend fun deleteLocalOnly(localId: Long)
}
