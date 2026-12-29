package com.example.garden.repository.skipMarks

import android.util.Log
import com.example.garden.database.entities.LinkData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SkipMarksRepositoryImpl(
    /** Поиск продолжается, даже если плеер закрыли */
    private val scope: CoroutineScope,
    /** Таймкоды серии AniLibria по её id */
    private val getWebMarks: suspend (episodeId: String) -> Result<SkipMarks>
) : SkipMarksRepository {

    override fun getMarks(link: LinkData): Flow<SkipMarks?> = when (link) {
        is LinkData.AniLibriaEpisode -> flow {
            emit(null)
            emit(getWebMarks(link.id).onFailure { Log.w("SkipMarks", "Таймкоды серии ${link.id}: ${it.message}") }.getOrNull())
        }

        is LinkData.Device -> flow {
            emit(null)
        }

        else -> flowOf(null)
    }
}
