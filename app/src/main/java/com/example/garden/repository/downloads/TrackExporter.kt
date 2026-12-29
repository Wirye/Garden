package com.example.garden.repository.downloads

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.artistNames
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_NAME_LENGTH = 120
private val FORBIDDEN_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

/** Файл трека лежит в данных приложения: другим приложениям он не виден, и его можно экспортировать */
val ObjectData.Card.Music.downloadedFile: File?
    get() = (song as? LinkData.Device)?.path?.takeIf { it.startsWith("/") }?.let { File(it) }

/** «Исполнитель - Название» без знаков, которые нельзя использовать в имени файла. */
fun ObjectData.Card.Music.exportName(): String =
    listOf(artistNames().joinToString(", "), name)
        .map { it.replace(FORBIDDEN_CHARS, "_").trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" - ")
        .take(MAX_NAME_LENGTH)
        .trim('.', ' ')
        .ifEmpty { "track" }

/** Копирует скачанный трек в системную папку «Музыка». Если такое имя занято, Android сам добавит номер. */
class TrackExporter(private val context: Context) {

    suspend fun export(card: ObjectData.Card.Music): Boolean = withContext(Dispatchers.IO) {
        val file = card.downloadedFile?.takeIf { it.isFile } ?: return@withContext false
        val type = audioType(file.extension.lowercase())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${card.exportName()}.${type.extension}")
            put(MediaStore.MediaColumns.MIME_TYPE, type.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC)
            // пока файл не дописан, другие приложения его не видят
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        try {
            val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore не создал файл")
            try {
                val output = resolver.openOutputStream(uri) ?: throw IOException("MediaStore не открыл файл")
                output.use { target -> file.inputStream().use { it.copyTo(target) } }
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            true
        } catch (e: Exception) {
            Log.e(DOWNLOADS_LOG_TAG, "Не удалось экспортировать $file: ${e.message}", e)
            false
        }
    }

    private class AudioType(val extension: String, val mime: String)

    private fun audioType(extension: String): AudioType = when (extension) {
        "m4a", "mp4" -> AudioType("m4a", "audio/mp4")
        "mp3" -> AudioType("mp3", "audio/mpeg")
        "opus", "ogg" -> AudioType(extension, "audio/ogg")
        // .webm Android считает видео и в папку с музыкой не пустит
        "webm", "weba" -> AudioType("weba", "audio/webm")
        else -> AudioType(extension, "audio/$extension")
    }
}
