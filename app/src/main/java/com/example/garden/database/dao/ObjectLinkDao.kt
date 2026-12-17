package com.example.garden.database.dao

import android.util.Log
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.garden.database.entities.ObjectLinkEntity
import com.example.garden.database.entities.ObjectEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ObjectLinkDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLink(link: ObjectLinkEntity): Long   // -1, если такая связь уже есть

    @Query("SELECT EXISTS(SELECT 1 FROM object_links WHERE objectId = :targetId AND targetId = :objectId)")
    suspend fun reverseLinkExists(objectId: Long, targetId: Long): Boolean

    /** true, если связь добавлена */
    @Transaction
    suspend fun addLink(objectId: Long, targetId: Long): Boolean {
        if (objectId == targetId) return false                 // связь на самого себя
        if (reverseLinkExists(objectId, targetId)) return false // обратная связь
        return insertLink(ObjectLinkEntity(objectId, targetId)) != -1L
    }

    @Query("SELECT targetId FROM object_links WHERE objectId = :objectId LIMIT 1")
    fun getLink(objectId: Long): Flow<Long>

    @Query("DELETE FROM object_links WHERE objectId = :objectId")
    suspend fun removeLink(objectId: Long)

    // Все связанные объекты (в обе стороны)
    @Query("""
    SELECT o.* FROM objectData o
    WHERE o.id != :id
      AND o.id IN (
          SELECT COALESCE(
              (SELECT targetId FROM object_links WHERE objectId = :id LIMIT 1), :id
          )
          UNION
          SELECT l.objectId FROM object_links l
          WHERE l.targetId = COALESCE(
              (SELECT targetId FROM object_links WHERE objectId = :id LIMIT 1), :id
          )
      )
""")
    fun getRelatedObjects(id: Long): Flow<List<ObjectEntity>>

    @Query("""
    SELECT rid FROM (
        SELECT COALESCE(
            (SELECT targetId FROM object_links WHERE objectId = :id LIMIT 1), :id
        ) AS rid
        UNION
        SELECT l.objectId FROM object_links l
        WHERE l.targetId = COALESCE(
            (SELECT targetId FROM object_links WHERE objectId = :id LIMIT 1), :id
        )
    )
    WHERE rid != :id
""")
    fun getRelatedObjectIds(id: Long): Flow<List<Long>>

    // Валидные: на них ссылаются, а сами они ни на кого не ссылаются
    @Query("""
        SELECT o.* FROM objectData o
        WHERE EXISTS (SELECT 1 FROM object_links l WHERE l.targetId = o.id)
          AND NOT EXISTS (SELECT 1 FROM object_links l WHERE l.objectId = o.id)
    """)
    fun getValidObjects(): Flow<List<ObjectEntity>>

    @Query("""
        SELECT o.id FROM objectData o
        WHERE EXISTS (SELECT 1 FROM object_links l WHERE l.objectId = o.id)
    """)
    fun getInvalidObjectsIds(): Flow<List<Long>>

    @Query("UPDATE OR IGNORE object_links SET targetId = :newTargetId WHERE targetId = :oldTargetId")
    suspend fun redirectTargetLinks(oldTargetId: Long, newTargetId: Long)

    @Query("DELETE FROM object_links WHERE targetId = :oldTargetId")
    suspend fun removeOldTargetLinks(oldTargetId: Long)

    /**
     * Умное создание связи:
     * 1. Создает связь (objectId -> targetId).
     * 2. Перенаправляет все объекты, ранее ссылавшиеся на objectId, на targetId.
     */
    @Transaction
    suspend fun addSmartLink(objectId: Long, targetId: Long?): Boolean {
        Log.e("ODSA", "$targetId  $objectId")
        if (targetId != null) {
            if (objectId == targetId) return false
            if (reverseLinkExists(objectId, targetId)) return false

            val inserted = insertLink(ObjectLinkEntity(objectId, targetId)) != -1L
            if (inserted) {
                // Перенаправляем все входящие ссылки с objectId на targetId
                redirectTargetLinks(oldTargetId = objectId, newTargetId = targetId)
                // Удаляем возможные оставшиеся ссылки, если UPDATE проигнорировал дубликаты
                removeOldTargetLinks(oldTargetId = objectId)
            }
            return inserted
        } else {
            removeLink(objectId)
            return true
        }
    }
}
