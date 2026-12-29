package com.example.garden.utils

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

internal const val COVERS_DIR = "track_covers"
private const val TAG = "TrackArtwork"

/**
 * Достаёт встроенную обложку из аудиофайла и сохраняет её в постоянное хранилище приложения.
 *
 * Возвращает [ImageData.Device] с абсолютным путём к сохранённой картинке или null,
 * если в файле нет обложки (или файл не читается).
 *
 * Про «пожизненность»:
 * - файл лежит в filesDir, а не в cache: система его не чистит, он живёт, пока установлено приложение;
 * - имя файла - хэш от пути трека, поэтому повторный вызов для того же трека ничего не читает заново
 *   и возвращает тот же путь (идемпотентно);
 * - байты пишутся как есть (без перекодирования), качество обложки не теряется.
 *
 * @param forceRefresh перечитать обложку из файла, даже если она уже сохранена (например, тег поменяли)
 */
suspend fun extractTrackBanner(
    context: Context,
    track: LinkData.Device,
    forceRefresh: Boolean = false,
): ImageData.Device? = withContext(Dispatchers.IO) {
    val appContext = context.applicationContext
    val dir = File(appContext.filesDir, COVERS_DIR).apply { mkdirs() }
    val key = sha1(track.path)

    fun savedFiles() = dir.listFiles { f -> f.nameWithoutExtension == key && f.extension != "tmp" }.orEmpty()

    if (!forceRefresh) {
        savedFiles().firstOrNull { it.length() > 0L }?.let {
            return@withContext ImageData.Device(it.absolutePath)
        }
    }

    val bytes = readEmbeddedPicture(appContext, track.path) ?: return@withContext null
    if (!isDecodableImage(bytes)) return@withContext null

    // старая версия (возможно, с другим расширением) больше не нужна
    savedFiles().forEach { it.delete() }

    val target = File(dir, "$key.${imageExtension(bytes)}")
    val tmp = File(dir, "$key.tmp")
    try {
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) return@withContext null
    } catch (e: Exception) {
        Log.e(TAG, "Cannot save artwork: ${e.message}")
        return@withContext null
    } finally {
        tmp.delete() // после успешного rename файла уже нет, это безопасно
    }
    ImageData.Device(target.absolutePath)
}

private fun readEmbeddedPicture(context: Context, path: String): ByteArray? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, trackSourceUri(path))
        retriever.embeddedPicture
    } catch (e: Exception) {
        Log.e(TAG, "Cannot read embedded picture: ${e.message}")
        null
    } finally {
        runCatching { retriever.release() }
    }
}

/** Путь вида /storage/... или content://... - как и в остальном проекте. */
internal fun trackSourceUri(path: String): Uri =
    if (path.startsWith("/")) Uri.fromFile(File(path)) else path.toUri()

private fun isDecodableImage(bytes: ByteArray): Boolean {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    return options.outWidth > 0 && options.outHeight > 0
}

private fun imageExtension(b: ByteArray): String = when {
    b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "jpg"
    b.size > 4 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() &&
            b[2] == 'N'.code.toByte() && b[3] == 'G'.code.toByte() -> "png"
    b.size > 12 && String(b, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(b, 8, 4, Charsets.US_ASCII) == "WEBP" -> "webp"
    else -> "img" // Coil определяет формат по содержимому, расширение не важно
}

internal fun sha1(text: String): String =
    MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }
