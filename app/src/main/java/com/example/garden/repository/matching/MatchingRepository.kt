package com.example.garden.repository.matching

/**
 * Полная проверка локальной карточки (уровень 2): страницы карточек и плеер.
 * Кроме ручной связи, только она пишет externalId.
 */
interface MatchingRepository {
    /** Найти карточке пару в источнике. Возвращает externalId, если он есть или нашёлся */
    suspend fun match(localId: Long): String?

    /** «Это не тот»: разорвать автосвязь, запомнить id и поискать другую пару */
    suspend fun rejectMatch(localId: Long)
}
