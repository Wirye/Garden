package com.example.garden.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.database.entities.ObjectData
import com.example.garden.utils.getElementType
import com.example.garden.utils.isLocalId
import com.example.garden.utils.toLongId
import com.example.garden.viewmodel.MainViewModel
import kotlinx.coroutines.flow.flowOf

/**
 * Сохранённая карточка в том виде, в каком она сейчас в БД. Веб-карточка возвращается как есть, пока её не сохранят:
 * после этого открытая страница сама переключается на локальную версию.
 */
@Composable
inline fun <reified T : ObjectData.Card> MainViewModel.rememberSavedCard(card: T): T {
    val entity = remember(this, card.id) {
        val externalId = card.externalId
        when {
            card.id.isLocalId() -> getObjectByIdAsFlow(card.id.toLongId())
            externalId != null -> observeByExternalId(externalId, card.getElementType())
            else -> flowOf(null)
        }
    }.collectAsStateWithLifecycle(initialValue = null).value
    return entity?.info?.injectLocalObjectEntityData(entity) as? T ?: card
}
