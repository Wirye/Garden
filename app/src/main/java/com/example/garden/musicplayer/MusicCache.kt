package com.example.garden.musicplayer

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

private const val MAX_BYTES = 500L * 1024 * 1024

enum class StreamKind(val id: String) { Audio("audio"), Video("video") }

/**
 * Прослушанное с YouTube. Один на всё приложение: SimpleCache не разрешает открыть одну папку дважды.
 *
 * Ключ: вид дорожки, id видео и формат. Временной ссылки в нём нет, поэтому кэш переживает её, а формат нужен,
 * чтобы куски разных файлов не смешались: в другой раз yt-dlp может выбрать другой.
 */
@OptIn(UnstableApi::class)
class MusicCache(context: Context) {
    val cache: Cache = SimpleCache(
        File(context.cacheDir, "music_cache"),
        LeastRecentlyUsedCacheEvictor(MAX_BYTES),
        StandaloneDatabaseProvider(context)
    )

    fun getKey(kind: StreamKind, videoId: String, formatId: String): String = "${prefix(kind, videoId)}$formatId"

    /** Дорожка, которая сохранена целиком: ей не нужны ни сеть, ни yt-dlp */
    fun findComplete(kind: StreamKind, videoId: String): String? =
        findKeys(kind, videoId).firstOrNull { key ->
            val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            length > 0L && cache.isCached(key, 0L, length)
        }

    /** Видео этого ролика уже показывали */
    fun hasVideo(videoId: String): Boolean = findKeys(StreamKind.Video, videoId).isNotEmpty()

    /** Файл не читается: в следующий раз его нужно получить заново */
    fun remove(videoId: String) = StreamKind.entries.forEach { kind ->
        findKeys(kind, videoId).forEach { cache.removeResource(it) }
    }

    private fun findKeys(kind: StreamKind, videoId: String): List<String> =
        cache.keys.filter { it.startsWith(prefix(kind, videoId)) }

    private fun prefix(kind: StreamKind, videoId: String): String = "${kind.id}/$videoId/"
}
