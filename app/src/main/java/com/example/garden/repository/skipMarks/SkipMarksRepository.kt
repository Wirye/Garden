package com.example.garden.repository.skipMarks

import com.example.garden.database.entities.LinkData
import kotlinx.coroutines.flow.Flow

/** Единственное место, откуда плеер узнаёт, что пропускать. */
interface SkipMarksRepository {
    /**
     * @param link то, что сейчас играет: серия AniLibria или файл на устройстве
     * @return null, пока таймкоды неизвестны. Для файла они могут появиться позже, прямо во время просмотра
     */
    fun getMarks(link: LinkData): Flow<SkipMarks?>

    /** Запомнить таймкоды файла, если они известны заранее */
    suspend fun save(link: LinkData.Device, marks: SkipMarks)
}
