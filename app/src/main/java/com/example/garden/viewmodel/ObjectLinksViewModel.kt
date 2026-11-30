package com.example.garden.viewmodel

import androidx.lifecycle.ViewModel
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.repository.objectLinks.ObjectLinksRepository
import kotlinx.coroutines.flow.Flow

class ObjectLinksViewModel(private val repository: ObjectLinksRepository) : ViewModel() {
    fun getRelatedObjects(id: Long): Flow<List<ObjectEntity>> = repository.getRelatedObjects(id)
    fun getInvalidObjectsIds(): Flow<List<Long>> = repository.getInvalidObjectsIds()
    fun getLink(objectId: Long): Flow<Long> = repository.getLink(objectId)
    suspend fun addSmartLink(objectId: Long, targetId: Long?): Boolean {
        return repository.addSmartLink(objectId, targetId)
    }
}
