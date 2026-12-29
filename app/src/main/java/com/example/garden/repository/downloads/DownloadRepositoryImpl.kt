package com.example.garden.repository.downloads

import android.util.Log
import com.example.garden.database.dao.DownloadDao
import com.example.garden.database.entities.DownloadEntity
import com.example.garden.database.entities.DownloadState
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LinkData
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.stream.StreamException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val DOWNLOADS_LOG_TAG = "Downloads"

class DownloadRepositoryImpl(
    private val dao: DownloadDao,
    private val objectRepository: ObjectRepository,
    private val processor: DownloadProcessor,
    private val files: DownloadFiles,
    /** Разбудить DownloadWorker */
    private val startWorker: () -> Unit,
    private val isOnline: () -> Boolean
) : DownloadRepository {

    override val downloads: Flow<List<DownloadEntity>> = dao.observeAll()

    private val _progress = MutableStateFlow<Map<Long, DownloadProgress>>(emptyMap())
    override val progress: StateFlow<Map<Long, DownloadProgress>> = _progress.asStateFlow()

    override suspend fun enqueue(
        cardId: Long,
        elementType: ElementType,
        title: String,
        requests: List<DownloadRequest>
    ) {
        if (requests.isEmpty()) return
        dao.enqueue(
            cardId = cardId,
            downloads = requests.map {
                DownloadEntity(
                    cardId = cardId,
                    elementType = elementType,
                    link = it.link,
                    target = it.target,
                    title = title,
                    state = if (it.link is LinkData.None) DownloadState.NeedsLink else DownloadState.Queued
                )
            }
        )
        startWorker()
    }

    /** Идущую загрузку остановит [process]: он следит за своей строкой */
    override suspend fun cancel(id: Long) {
        dao.delete(id)
        files.deleteTemp(id)
    }

    override suspend fun cancelAll() {
        dao.deleteAll()
        cleanUp()
    }

    override suspend fun retry(id: Long) {
        dao.updateState(id, DownloadState.Queued)
        startWorker()
    }

    override suspend fun setLink(id: Long, link: LinkData) {
        // недокачанный файл был от прежней ссылки
        files.deleteTemp(id)
        dao.updateLink(id, link, DownloadState.Queued)
        startWorker()
    }

    override suspend fun cleanUp() {
        dao.deleteWithoutCards()
        val ids = dao.observeAll().first().map { it.id }.toSet()
        files.cleanUp(downloadIds = ids, getCard = objectRepository::getRawById)
    }

    override suspend fun restoreInterrupted() = dao.replaceState(DownloadState.Running, DownloadState.Queued)

    override suspend fun getNext(): DownloadEntity? = dao.getFirst(DownloadState.Queued)

    override suspend fun process(download: DownloadEntity): DownloadResult {
        dao.updateState(download.id, DownloadState.Running)
        Log.d(DOWNLOADS_LOG_TAG, "Начали №${download.id} «${download.title}»: ${download.link}")
        try {
            val error = runWhileNeeded(download) {
                processor.process(download) { value -> _progress.update { it + (download.id to value) } }
            }
            return finish(download, error)
        } finally {
            _progress.update { it - download.id }
        }
    }

    /**
     * Выполняет [block], пока загрузка есть в очереди, а её карточка на месте и того же типа.
     *
     * @return null, если всё получилось, [CancellationException], если загрузка больше не нужна, иначе ошибка
     */
    private suspend fun runWhileNeeded(download: DownloadEntity, block: suspend () -> Unit): Exception? = coroutineScope {
        val job = async {
            try {
                block()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e
            }
        }
        val watcher = launch {
            combine(
                dao.observe(download.id),
                objectRepository.observeElementType(download.cardId)
            ) { row, elementType -> row != null && elementType == download.elementType.name }.first { !it }
            job.cancel()
        }
        try {
            job.await()
        } catch (e: CancellationException) {
            // остановили не загрузку, а всю работу: загрузка продолжится в следующий раз
            currentCoroutineContext().ensureActive()
            e
        } finally {
            watcher.cancel()
        }
    }

    private suspend fun finish(download: DownloadEntity, error: Exception?): DownloadResult = when {
        error == null || error is CancellationException -> {
            Log.d(DOWNLOADS_LOG_TAG, "№${download.id}: ${if (error == null) "готово" else "больше не нужна"}")
            dao.delete(download.id)
            files.deleteTemp(download.id)
            if (error == null) DownloadResult.Finished else DownloadResult.Cancelled
        }

        error is StreamException.NoNetwork || (error !is StreamException.VideoGone && !isOnline()) -> {
            Log.w(DOWNLOADS_LOG_TAG, "№${download.id}: нет сети")
            dao.updateState(download.id, DownloadState.Queued)
            DownloadResult.NoNetwork
        }

        else -> {
            Log.e(DOWNLOADS_LOG_TAG, "№${download.id}: ${error.message}", error)
            dao.updateState(download.id, DownloadState.Failed, error.message ?: error.javaClass.simpleName)
            DownloadResult.Failed
        }
    }
}
