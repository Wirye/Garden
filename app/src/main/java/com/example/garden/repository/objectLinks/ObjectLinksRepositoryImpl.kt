package com.example.garden.repository.objectLinks

import com.example.garden.database.dao.ObjectLinkDao
import kotlinx.coroutines.flow.Flow

class ObjectLinksRepositoryImpl(private val dao: ObjectLinkDao) : ObjectLinksRepository {
    override suspend fun addLink(objectId: Long, targetId: Long) = dao.addLink(objectId, targetId)
    override suspend fun addSmartLink(objectId: Long, targetId: Long?) = dao.addSmartLink(objectId, targetId)
    override suspend fun removeLink(objectId: Long) = dao.removeLink(objectId)
    override fun getRelatedObjects(id: Long) = dao.getRelatedObjects(id)
    override fun getRelatedObjectIds(id: Long) = dao.getRelatedObjectIds(id)
    override fun getValidObjects() = dao.getValidObjects()
    override fun getInvalidObjectsIds(): Flow<List<Long>> = dao.getInvalidObjectsIds()
    override fun getLink(objectId: Long): Flow<Long> = dao.getLink(objectId)
    override suspend fun removeOldTargetLinks(oldTargetId: Long) = dao.removeOldTargetLinks(oldTargetId)
}
