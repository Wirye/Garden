package com.example.garden.repository.stream

import java.io.File
import java.io.IOException
import com.example.garden.repository.downloads.DownloadProgress

/** Сколько раз пробовать получить ссылку, пока человек ждёт, если YouTube просит доказать, что мы не бот */
const val PLAY_ATTEMPTS = 3

data class StreamSource(
    val url: String,
    val headers: Map<String, String>,
    /** Один и тот же у одного и того же файла, в отличие от [url] */
    val formatId: String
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

    /**
     * YouTube не отдаёт видео без входа.
     * @param isBotCheck «Sign in to confirm you’re not a bot»: иногда проходит само. Остальное, например возраст, нет
     */
    class SignInRequired(val isBotCheck: Boolean, cause: Throwable? = null) : StreamException("YouTube просит войти в аккаунт", cause)

    /** YouTube ответил, что такого видео нет: удалено, скрыто или закрыто для этой страны */
    class VideoGone(details: String?, cause: Throwable? = null) :
        StreamException("Трек недоступен: ${details.orEmpty()}", cause)

    /** Поток не получен по другой причине: например, yt-dlp устарел */
    class Unavailable(details: String?, cause: Throwable? = null) :
        StreamException("Не удалось получить поток: ${details.orEmpty()}", cause)
}

data class YouTubeTrack(val videoId: String, val title: String, val author: String, val durationMs: Long?)

data class YouTubeAlbum(val title: String, val author: String, val imageUrl: String?, val tracks: List<YouTubeTrack>)

interface StreamRepository {
    /** @param attempts сколько раз пробовать, если YouTube просит доказать, что мы не бот */
    suspend fun getStreams(videoId: String, attempts: Int = PLAY_ATTEMPTS): Result<VideoStreams>

    /** Заранее получить ссылки, чтобы следующий трек начался без паузы */
    fun prefetch(videoId: String)

    /** Ссылка перестала работать: в следующий раз её нужно получить заново */
    fun invalidate(videoId: String)

    /** Скачать звук в папку [directory]. Недокачанный файл остаётся в ней, и следующий вызов его продолжит */
    suspend fun downloadAudio(videoId: String, directory: File, onProgress: (DownloadProgress) -> Unit): Result<File>

    /** Список треков альбома YouTube Music. Сами видео при этом не запрашиваются */
    suspend fun getAlbum(url: String): Result<YouTubeAlbum>

    /** Аватарка канала в исходном размере или null, если её нет */
    suspend fun getChannelAvatar(channelUrl: String): Result<String?>

    suspend fun getYtDlpVersion(): String?

    /**
     * true: установлена новая версия, false: обновлять нечего.
     * Ошибка [StreamException.Engine] значит, что yt-dlp не запускается, остальные относятся к сети и серверу.
     */
    suspend fun updateYtDlp(): Result<Boolean>
}
