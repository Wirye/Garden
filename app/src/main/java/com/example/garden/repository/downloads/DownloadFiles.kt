package com.example.garden.repository.downloads

import android.content.Context
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Папка загрузок: внутри неё у каждой карточки своя папка с её id.
 * В резервную копию Android она не попадает: там мало места, а скачать всё можно заново.
 */
class DownloadFiles(context: Context) {
    private val root = File(context.noBackupFilesDir, "downloads")
    private val temp = File(context.noBackupFilesDir, "downloads_temp")

    /** Пока файл уже на месте, а карточка о нём ещё не знает, уборка не должна принять его за лишний */
    private val mutex = Mutex()

    /** Здесь лежит недокачанное */
    fun tempDirectory(downloadId: Long): File = File(temp, downloadId.toString()).apply { mkdirs() }

    suspend fun deleteTemp(downloadId: Long) = withContext(Dispatchers.IO) {
        File(temp, downloadId.toString()).deleteRecursively()
    }

    /**
     * Переместить скачанное в папку карточки и записать новый адрес в карточку.
     *
     * @param update получает файл или папку на новом месте
     */
    suspend fun commit(source: File, cardId: Long, name: String, update: suspend (File) -> Unit) = mutex.withLock {
        val target = File(File(root, cardId.toString()), name)
        withContext(Dispatchers.IO) {
            target.deleteRecursively()
            source.moveTo(target)
        }
        update(target)
    }

    /** Удалить файлы, на которые больше не ссылается ни одна карточка, и начатое для удалённых загрузок. */
    suspend fun cleanUp(downloadIds: Set<Long>, getCard: suspend (Long) -> ObjectEntity?) = mutex.withLock {
        withContext(Dispatchers.IO) {
            temp.listFiles()?.forEach { if (it.name.toLongOrNull() !in downloadIds) it.deleteRecursively() }

            root.listFiles()?.forEach { directory ->
                val card = directory.name.toLongOrNull()?.let { getCard(it) }
                val used = card?.info?.devicePaths().orEmpty()
                directory.listFiles()?.forEach { file ->
                    val isUsed = used.any { it == file.path || it.startsWith(file.path + "/") }
                    if (!isUsed) file.deleteRecursively()
                }
                if (directory.listFiles().isNullOrEmpty()) directory.delete()
            }
        }
    }
}

/** Адреса всех файлов на устройстве, которые нужны карточке. */
private fun ObjectData.devicePaths(): List<String> = when (this) {
    is ObjectData.Card.Anime -> episodesList.flatMap { it.variants }.mapNotNull { it.link.devicePath() }
    is ObjectData.Card.Music -> listOfNotNull(song.devicePath(), horizontalVideo.devicePath())
    is ObjectData.Card.Manga -> chaptersList.flatMap { it.pages }.flatMap { it.variants }
        .mapNotNull { (it.content as? ImageData.Device)?.path }

    else -> emptyList()
}

private fun LinkData?.devicePath(): String? = (this as? LinkData.Device)?.path
