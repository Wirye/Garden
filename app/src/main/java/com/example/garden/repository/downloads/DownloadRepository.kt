package com.example.garden.repository.downloads

import com.example.garden.database.entities.DownloadEntity
import com.example.garden.database.entities.DownloadTarget
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LinkData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Что скачать и куда это записать. Без ссылки ([LinkData.None]) загрузка ждёт, пока её впишут */
data class DownloadRequest(val link: LinkData, val target: DownloadTarget)

sealed interface DownloadResult {
    data object Finished : DownloadResult

    /** Отменил пользователь, либо карточку удалили или сделали другой */
    data object Cancelled : DownloadResult
    data object Failed : DownloadResult

    /** Сети нет: загрузка осталась в очереди */
    data object NoNetwork : DownloadResult
}

interface DownloadRepository {
    val downloads: Flow<List<DownloadEntity>>

    /** Доля от 0 до 1 по id загрузки. Живёт в памяти: писать каждый процент в БД незачем */
    val progress: StateFlow<Map<Long, Float>>

    /** @param cardId локальная карточка-оригинал */
    suspend fun enqueue(cardId: Long, elementType: ElementType, title: String, requests: List<DownloadRequest>)

    suspend fun cancel(id: Long)
    suspend fun cancelAll()

    /** Ещё раз попробовать то, что не скачалось */
    suspend fun retry(id: Long)

    /** Вписали ссылку на YouTube или заменили ту, что не скачалась */
    suspend fun setLink(id: Long, link: LinkData)

    /** Карточку удалили или изменили: убрать её загрузки и файлы, которые больше никому не нужны */
    suspend fun cleanUp()

    // ── для DownloadWorker ──

    /** Загрузки, прерванные вместе с приложением, снова встают в очередь */
    suspend fun restoreInterrupted()
    suspend fun getNext(): DownloadEntity?
    suspend fun process(download: DownloadEntity): DownloadResult
}
