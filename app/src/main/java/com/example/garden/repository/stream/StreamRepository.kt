package com.example.garden.repository.stream

import java.io.IOException

data class StreamSource(
    val url: String,
    val headers: Map<String, String>
)

/** Прямые ссылки на поток. Они временные: живут только в памяти, в БД их хранить нельзя. */
data class VideoStreams(
    val audio: StreamSource,
    /** Дорожка без звука для режима видео */
    val video: StreamSource?,
    val durationMs: Long?,
    val expiresAtMs: Long
)

/** IOException, чтобы ошибка доходила до плеера через DataSource. */
sealed class StreamException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    class NoNetwork : StreamException("Нет сети")

    /** yt-dlp не запускается на этом устройстве или в этой сборке: сеть ни при чём */
    class Engine(details: String?, cause: Throwable? = null) : StreamException(details.orEmpty(), cause)

    /** Видео удалено, закрыто, либо yt-dlp устарел */
    class Unavailable(details: String?, cause: Throwable? = null) :
        StreamException("Не удалось получить поток: ${details.orEmpty()}", cause)
}

interface StreamRepository {
    suspend fun getStreams(videoId: String): Result<VideoStreams>

    /** Заранее получить ссылки, чтобы следующий трек начался без паузы */
    fun prefetch(videoId: String)

    /** Ссылка перестала работать: в следующий раз её нужно получить заново */
    fun invalidate(videoId: String)

    suspend fun getYtDlpVersion(): String?

    /**
     * true: установлена новая версия, false: обновлять нечего.
     * Ошибка [StreamException.Engine] значит, что yt-dlp не запускается, остальные относятся к сети и серверу.
     */
    suspend fun updateYtDlp(): Result<Boolean>
}
