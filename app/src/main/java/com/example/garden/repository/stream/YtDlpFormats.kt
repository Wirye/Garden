package com.example.garden.repository.stream

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val NONE = "none"
private const val MAX_VIDEO_HEIGHT = 720
private const val DEFAULT_LIFETIME_MS = 60 * 60_000L

/** Нужная часть ответа yt-dlp --dump-json. */
@Serializable
data class YtDlpInfo(
    /** Секунды */
    val duration: Double? = null,
    val formats: List<YtDlpFormat> = emptyList()
)

@Serializable
data class YtDlpFormat(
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

    fun toStreamSource() = StreamSource(url = url.orEmpty(), headers = httpHeaders)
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
