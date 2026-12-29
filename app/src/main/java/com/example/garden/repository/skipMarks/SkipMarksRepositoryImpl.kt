package com.example.garden.repository.skipMarks

import android.util.Log
import com.example.garden.database.dao.SkipMarksDao
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.SkipMarksEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SkipMarksRepositoryImpl(
    private val dao: SkipMarksDao,
    /** Поиск продолжается, даже если плеер закрыли */
    private val scope: CoroutineScope,
    /** Таймкоды серии AniLibria по её id */
    private val getWebMarks: suspend (episodeId: String) -> Result<SkipMarks>,
    /** null, пока искать таймкоды в файлах нечем */
    private val detector: SkipMarksDetector? = null
) : SkipMarksRepository {

    /** Анализ видео тяжёлый: файлы проверяются по одному */
    private val detectMutex = Mutex()

    override fun getMarks(link: LinkData): Flow<SkipMarks?> = when (link) {
        is LinkData.AniLibriaEpisode -> flow {
            emit(null)
            emit(getWebMarks(link.id).onFailure { Log.w("SkipMarks", "Таймкоды серии ${link.id}: ${it.message}") }.getOrNull())
        }

        is LinkData.Device -> flow {
            detect(link.path)
            emitAll(dao.observe(link.path).map { it?.toSkipMarks() })
        }

        else -> flowOf(null)
    }

    override suspend fun save(link: LinkData.Device, marks: SkipMarks) = dao.upsert(marks.toEntity(link.path))

    private fun detect(path: String) {
        if (detector == null) return
        scope.launch {
            detectMutex.withLock {
                // пока ждали очереди, файл могли уже проверить
                if (dao.get(path) != null) return@withLock
                try {
                    dao.upsert(detector.detect(path).toEntity(path))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("SkipMarks", "Не удалось проверить $path: ${e.message}", e)
                }
            }
        }
    }

    private fun SkipMarks.toEntity(source: String) = SkipMarksEntity(
        source = source,
        openingStartMs = opening?.startMs,
        openingEndMs = opening?.endMs,
        endingStartMs = ending?.startMs,
        endingEndMs = ending?.endMs
    )

    private fun SkipMarksEntity.toSkipMarks() = SkipMarks(
        opening = if (openingStartMs != null && openingEndMs != null) SkipRange(openingStartMs, openingEndMs) else null,
        ending = if (endingStartMs != null && endingEndMs != null) SkipRange(endingStartMs, endingEndMs) else null
    )
}
