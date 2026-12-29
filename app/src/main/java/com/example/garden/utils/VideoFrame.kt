package com.example.garden.utils

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "VideoFrame"
private const val FRAMES_DIR = "video_frames"
private const val JPEG_QUALITY = 90
private const val TIMEOUT_MS = 10_000

/** Превью ролика, от лучшего к худшему: первое есть не у всех, зато у второго нет чёрных полос */
private val PREVIEWS = listOf("maxresdefault", "mqdefault")

private fun previewUrl(videoId: String, name: String) = "https://i.ytimg.com/vi/$videoId/$name.jpg"

/**
 * Кадр из видео вместо обложки: у файла первый, у YouTube превью ролика. В карточку не записывается.
 * null, если узнать не удалось.
 */
suspend fun findVideoFrame(context: Context, link: LinkData): ImageData? = withContext(Dispatchers.IO) {
    when (link) {
        is LinkData.Device -> {
            val file = File(context.cacheDir, "$FRAMES_DIR/${sha1(link.path)}.jpg")
            if (file.length() > 0L || saveFirstFrame(context, link.path, file)) ImageData.Device(file.absolutePath) else null
        }

        is LinkData.Url -> link.youTubeVideoId()?.let { findPreview(it) }?.let { ImageData.Url(it) }
        else -> null
    }
}

/** Тот же кадр, но файлом в постоянном хранилище: такую обложку можно записать в карточку. */
suspend fun saveVideoFrame(context: Context, link: LinkData): ImageData.Device? = withContext(Dispatchers.IO) {
    val directory = File(context.filesDir, COVERS_DIR)
    val file: File
    val isSaved = when (link) {
        is LinkData.Device -> {
            file = File(directory, "frame_${sha1(link.path)}.jpg")
            saveFirstFrame(context, link.path, file)
        }

        is LinkData.Url -> {
            val videoId = link.youTubeVideoId() ?: return@withContext null
            file = File(directory, "frame_$videoId.jpg")
            savePreview(videoId, file)
        }

        else -> return@withContext null
    }
    if (isSaved) ImageData.Device(file.absolutePath) else null
}

private fun saveFirstFrame(context: Context, path: String, target: File): Boolean {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, trackSourceUri(path))
        val frame = retriever.getFrameAtTime(0L) ?: return false
        target.replaceWith { output -> frame.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output) }
        true
    } catch (e: Exception) {
        Log.w(TAG, "Кадр не получен: ${e.message}")
        false
    } finally {
        runCatching { retriever.release() }
    }
}

private fun findPreview(videoId: String): String? = try {
    PREVIEWS.map { previewUrl(videoId, it) }.firstOrNull { url -> request(url, "HEAD") { it.responseCode == 200 } }
} catch (e: IOException) {
    Log.w(TAG, "Превью не получено: ${e.message}")
    null
}

private fun savePreview(videoId: String, target: File): Boolean {
    val url = findPreview(videoId) ?: return false
    return try {
        request(url, "GET") { connection ->
            connection.inputStream.use { input -> target.replaceWith { input.copyTo(it) } }
        }
        true
    } catch (e: IOException) {
        Log.w(TAG, "Превью не сохранено: ${e.message}")
        false
    }
}

private fun <T> request(url: String, method: String, block: (HttpURLConnection) -> T): T {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.requestMethod = method
    connection.connectTimeout = TIMEOUT_MS
    connection.readTimeout = TIMEOUT_MS
    return try {
        block(connection)
    } finally {
        connection.disconnect()
    }
}

/** Недописанный файл не должен остаться вместо картинки */
private fun File.replaceWith(write: (OutputStream) -> Unit) {
    parentFile?.mkdirs()
    val temp = File("$path.tmp")
    try {
        temp.outputStream().use(write)
        if (!temp.renameTo(this)) throw IOException("Не удалось сохранить $this")
    } finally {
        temp.delete()
    }
}
