package com.example.garden.repository.stream

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.example.garden.repository.downloads.DownloadProgress

private const val NONE = "none"
private val LAST_MODIFIED = Regex("""[?&/]lmt[=/](\d+)""")
private const val MAX_VIDEO_HEIGHT = 720
private const val DEFAULT_LIFETIME_MS = 60 * 60_000L

/** Нужная часть ответа yt-dlp --dump-json. */
@Serializable
data class YtDlpInfo(
    /** Секунды */
    val duration: Double? = null,
    val channel: String? = null,
    val formats: List<YtDlpFormat> = emptyList()
) {
    /** На каналах «Ado - Topic» вместо видео неподвижная обложка */
    val isStillImage: Boolean get() = channel.orEmpty().endsWith(TOPIC_SUFFIX)
}

@Serializable
data class YtDlpFormat(
    @SerialName("format_id") val formatId: String? = null,
    val url: String? = null,
    val ext: String? = null,
    val protocol: String? = null,
    /** "none", если дорожки нет */
    val vcodec: String? = null,
    val acodec: String? = null,
    /** Битрейт звука, кбит/с */
    val abr: Double? = null,
    val height: Int? = null,
    @SerialName("http_headers") val httpHeaders: Map<String, String> = emptyMap()
) {
    val hasAudio: Boolean get() = !acodec.isNullOrBlank() && acodec != NONE
    val hasVideo: Boolean get() = !vcodec.isNullOrBlank() && vcodec != NONE

    /** Обычный файл по HTTP: плейлисты HLS и DASH плееру пришлось бы открывать иначе */
    val isPlainHttp: Boolean get() = !url.isNullOrBlank() && (protocol == "https" || protocol == "http")

    fun toStreamSource() = StreamSource(
        url = url.orEmpty(),
        headers = httpHeaders,
        // lmt: когда YouTube закодировал файл. Перекодированный файл того же формата это уже другие байты
        formatId = listOfNotNull(formatId ?: ext, url?.let { LAST_MODIFIED.find(it) }?.groupValues?.get(1)).joinToString("-")
    )
}

/** Нужная часть ответа yt-dlp --flat-playlist --dump-single-json. */
@Serializable
data class YtDlpPlaylist(
    val title: String? = null,
    val uploader: String? = null,
    val channel: String? = null,
    val thumbnails: List<YtDlpThumbnail>? = null,
    val entries: List<YtDlpEntry?> = emptyList()
)

@Serializable
data class YtDlpEntry(
    val id: String? = null,
    val title: String? = null,
    val uploader: String? = null,
    val channel: String? = null,
    /** Секунды */
    val duration: Double? = null
)

@Serializable
data class YtDlpThumbnail(val id: String? = null, val url: String? = null, val width: Int? = null)

private const val ALBUM_PREFIX = "Album - "
private const val TOPIC_SUFFIX = " - Topic"

/** Автоматические каналы исполнителей называются «Ado - Topic». */
fun String.withoutTopic(): String = removeSuffix(TOPIC_SUFFIX).trim()

fun YtDlpPlaylist.toAlbum(): YouTubeAlbum? {
    val tracks = entries.filterNotNull().mapNotNull { entry ->
        val videoId = entry.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        // удалённые видео остаются в списке без названия
        val name = entry.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        YouTubeTrack(
            videoId = videoId,
            title = name,
            author = (entry.uploader ?: entry.channel).orEmpty().withoutTopic(),
            durationMs = entry.duration?.let { (it * 1000).toLong() }
        )
    }
    if (tracks.isEmpty()) return null
    return YouTubeAlbum(
        title = title.orEmpty().removePrefix(ALBUM_PREFIX),
        author = (uploader ?: channel)?.withoutTopic()?.ifEmpty { null }
            ?: tracks.map { it.author }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty(),
        imageUrl = thumbnails.orEmpty().filter { !it.url.isNullOrBlank() }.maxByOrNull { it.width ?: 0 }?.url,
        tracks = tracks
    )
}

/** Лучшая дорожка без видео, а если таких нет, самое лёгкое видео со звуком. */
fun List<YtDlpFormat>.bestAudio(): YtDlpFormat? {
    val playable = filter { it.isPlainHttp && it.hasAudio }
    return playable.filter { !it.hasVideo }.maxByOrNull { it.abr ?: 0.0 }
        ?: playable.minByOrNull { it.height ?: Int.MAX_VALUE }
}

/** Видео не выше 720p: звук идёт отдельно, поэтому дорожка без него подходит лучше. */
fun List<YtDlpFormat>.bestVideo(): YtDlpFormat? =
    filter { it.isPlainHttp && it.hasVideo && (it.height ?: 0) in 1..MAX_VIDEO_HEIGHT }
        .maxWithOrNull(
            compareBy<YtDlpFormat> { it.height ?: 0 }
                .thenBy { !it.hasAudio }
                .thenBy { it.ext == "mp4" }
        )

/** Срок действия указан в самой ссылке: expire=<unix-время>. */
fun expiresAtMs(url: String, nowMs: Long): Long =
    Regex("""[?&/]expire[=/](\d+)""").find(url)?.groupValues?.get(1)?.toLongOrNull()?.times(1000)
        ?: (nowMs + DEFAULT_LIFETIME_MS)

private const val AVATAR_ID = "avatar_uncropped"

fun YtDlpPlaylist.avatarUrl(): String? = thumbnails.orEmpty().firstOrNull { it.id == AVATAR_ID }?.url?.ifBlank { null }

private val DOWNLOAD_SIZE = Regex("""\bof\s+(~?)\s*([\d.]+)([KMGT]?)iB""")

/** Доля и вес из строки «[download]  12.3% of ~ 3.45MiB at 1.20MiB/s ETA 00:02». */
fun parseDownloadProgress(percent: Float, line: String): DownloadProgress {
    val (about, number, unit) = DOWNLOAD_SIZE.find(line)?.destructured ?: return DownloadProgress((percent / 100f).coerceIn(0f, 1f))
    val scale = 1L shl (10 * (" KMGT".indexOf(unit.ifEmpty { " " })))
    return DownloadProgress(
        fraction = (percent / 100f).coerceIn(0f, 1f),
        totalBytes = number.toDoubleOrNull()?.let { (it * scale).toLong() },
        isEstimated = about.isNotEmpty()
    )
}

private const val ERROR_PREFIX = "ERROR:"

/** Строка с ошибкой: с ключом --verbose вокруг неё ещё журнал работы и трассировка Python. */
fun ytDlpError(stderr: String): String? {
    val lines = stderr.lines().filter { it.isNotBlank() }
    return lines.lastOrNull { it.startsWith(ERROR_PREFIX) } ?: lines.lastOrNull()
}

/** «Sign in to confirm you’re not a bot» или «Sign in to confirm your age» */
fun isSignInError(error: String): Boolean = "Sign in to confirm" in error

private val GONE = listOf(
    "video unavailable", "this video is not available", "no longer available", "private video", "video is private",
    "has been removed", "has been terminated", "not made this video available in your country"
)

/** Видео на YouTube нет, и повтор ничего не изменит */
fun isVideoGoneError(error: String): Boolean = GONE.any { it in error.lowercase() }

fun isBotCheckError(error: String): Boolean = "not a bot" in error
