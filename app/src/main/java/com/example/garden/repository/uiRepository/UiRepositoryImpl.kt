package com.example.garden.repository.uiRepository

import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.example.garden.database.ObjectWithChilds2
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.PageType
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.webObjects.WebObjectsRepository
import com.example.garden.ui.utils.availableCardTypes
import com.example.garden.utils.asReadOnly
import com.example.garden.utils.getElementType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Больше карточек на главных экранах карусель не показывает: остальные открываются через «Смотреть все» */
const val MAX_CARDS_IN_CAROUSEL = 30

class UiRepositoryImpl(
    private val objectRepository: ObjectRepository,
    private val webObjectsRepository: WebObjectsRepository
) : UiRepository {
    override fun getPagePagingObjects(page: PageType, scope: CoroutineScope): Flow<PagingData<ObjectWithChilds2>> {
        // cachedIn до combine: изменение списков не перезагружает страницу с начала
        return objectRepository.getPagePagingObjects(page)
            .cachedIn(scope)
            .combine(webObjectsRepository.getSystemCollections()) { pagingData, collections ->
                pagingData.map { carousel ->
                    val collectionType = carousel.parent.carouselCollectionType
                    if (collectionType.isAddCardEnable) return@map carousel

                    val allowedTypes = carousel.parent.carouselType.availableCardTypes()
                    carousel.copy(
                        childs = collections[collectionType].orEmpty()
                            .filter { it.getElementType() in allowedTypes }
                            .take(MAX_CARDS_IN_CAROUSEL)
                            // правят и удаляют карточки там, где они лежат, а не в системных каруселях
                            .mapIndexed { index, card -> card.copyWithPosition(index).asReadOnly() }
                            .filterIsInstance<ObjectData.Card>()
                    )
                }
            }
    }
}
