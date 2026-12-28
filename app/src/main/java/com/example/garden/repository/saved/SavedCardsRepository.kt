package com.example.garden.repository.saved

import com.example.garden.database.entities.ObjectData

/** Карточки, которые из сети становятся локальными. Они лежат в карусели «Сохранённое». */
interface SavedCardsRepository {
    /** Локальная версия карточки, если она есть */
    suspend fun findLocal(card: ObjectData.Card): ObjectData.Card?

    /** Создать локальную карточку с данными этой. Если она уже есть, второй не появится. Возвращает id оригинала */
    suspend fun save(card: ObjectData.Card): Long

    /** Поискать карточке пару в источнике, не дожидаясь результата */
    fun match(id: Long)
}
