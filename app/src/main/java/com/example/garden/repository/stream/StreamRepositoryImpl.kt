package com.example.garden.repository.stream

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.garden.repository.downloads.DownloadProgress
import com.example.garden.utils.isOnline
import com.example.garden.utils.youTubeUrl
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** Каждый запуск yt-dlp это отдельный процесс Python: больше двух сразу телефону тяжело. */
private const val MAX_PROCESSES = 2

/** Запас, чтобы ссылка не протухла посреди трека */
private const val EXPIRY_MARGIN_MS = 10 * 60_000L

/**
 * Сколько раз пробовать, если YouTube просит доказать, что мы не бот. Сам yt-dlp такой ответ не повторяет:
 * --extractor-retries действует только на сбои сети и сервера.
 */
private const val DOWNLOAD_ATTEMPTS = 5

/** Пауза между такими попытками. Она случайная, чтобы запросы не шли ровно по часам */
private val BOT_CHECK_PAUSE_MS = 5_000L..6_000L

/** Повторы после сбоев сети: их делает сам yt-dlp */
private const val NETWORK_RETRIES = 3
private const val NETWORK_RETRY_PAUSE_SECONDS = 5

/** Ночные сборки yt-dlp выходят почти каждый день */
private val UPDATE_INTERVAL = 1.days

/** Когда снова проверить обновление, если в прошлый раз не вышло */
private val UPDATE_RETRY_INTERVAL = 1.hours

/** Сколько не готовить следующий трек заранее после такой ошибки */
private val SIGN_IN_PAUSE = 10.minutes

private const val AUDIO_FILE_NAME = "audio"

/** По нему в Logcat видны запуск и обновление yt-dlp */
const val YT_DLP_LOG_TAG = "YtDlp"

/** Архив с Python, который youtubedl-android распаковывает при первом запуске */
private const val PYTHON_LIBRARY = "libpython.zip.so"

/**
 * Потоки YouTube через yt-dlp (youtubedl-android).
 *
 * YouTube требует выполнять JavaScript: библиотека начиная с 0.18.1 содержит QuickJS и сама передаёт его
 * yt-dlp ключом --js-runtimes. Решение занимает заметное время, поэтому кеш yt-dlp включён,
 * а ссылки следующего трека запрашиваются заранее.
 */
class StreamRepositoryImpl(
    private val context: Context,
    private val scope: CoroutineScope,
    private val cookies: YouTubeCookies
) : StreamRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val cache = ConcurrentHashMap<String, VideoStreams>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val processes = Semaphore(MAX_PROCESSES)
    private val initMutex = Mutex()
    private val updateMutex = Mutex()
    private var initialized = false

    @Volatile
    private var version: String? = null

    /** Время изменения этого файла: когда yt-dlp в последний раз проверяли на обновления */
    private val updateMark = File(context.noBackupFilesDir, "yt-dlp-checked")

    @Volatile
    private var updateTriedAt: TimeSource.Monotonic.ValueTimeMark? = null

    @Volatile
    private var signInRequiredAt: TimeSource.Monotonic.ValueTimeMark? = null

    /** Отсюда yt-dlp запускает youtubedl-android */
    private val ytDlpBinary =
        File(context.noBackupFilesDir, "${YoutubeDL.baseName}/${YoutubeDL.ytdlpDirName}/${YoutubeDL.ytdlpBin}")

    /** Первый запуск распаковывает Python, это несколько секунд */
    private suspend fun ensureInitialized() = initMutex.withLock {
        if (!initialized) {
            withContext(Dispatchers.IO) {
                val libraries = File(context.applicationInfo.nativeLibraryDir)
                Log.d(YT_DLP_LOG_TAG, "Запуск движка. ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
                Log.d(YT_DLP_LOG_TAG, "Библиотеки в $libraries: ${libraries.list()?.joinToString().orEmpty().ifEmpty { "пусто" }}")
                if (!File(libraries, PYTHON_LIBRARY).exists()) {
                    throw StreamException.Engine("в сборке нет $PYTHON_LIBRARY, нужен jniLibs.useLegacyPackaging = true")
                }
                try {
                    val start = TimeSource.Monotonic.markNow()
                    YoutubeDL.init(context)
                    Log.d(
                        YT_DLP_LOG_TAG,
                        "Python распакован за ${start.elapsedNow()}. Файл yt-dlp: $ytDlpBinary, ${ytDlpBinary.length()} байт"
                    )
                } catch (e: Exception) {
                    throw StreamException.Engine(e.cause?.message ?: e.message, e)
                }
            }
            initialized = true
        }
    }

    /** Спрашиваем сам yt-dlp: так видна и версия из библиотеки, и то, что он вообще запускается */
    private suspend fun readVersion(): String {
        ensureInitialized()
        return processes.withPermit { askVersion() }
    }

    private suspend fun askVersion(): String {
        val request = YoutubeDLRequest(emptyList<String>()).addOption("--version")
        Log.d(YT_DLP_LOG_TAG, "Спрашиваем версию у самого yt-dlp")
        val start = TimeSource.Monotonic.markNow()
        return try {
            runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, null, null).out.trim() }
                .also { Log.d(YT_DLP_LOG_TAG, "Версия $it, ответ за ${start.elapsedNow()}") }
        } catch (e: YoutubeDLException) {
            throw StreamException.Engine(e.message?.lineSequence()?.lastOrNull { it.isNotBlank() }, e)
        }
    }

    override suspend fun getStreams(videoId: String, attempts: Int): Result<VideoStreams> =
        locks.getOrPut(videoId) { Mutex() }.withLock {
            cached(videoId)?.let { return@withLock Result.success(it) }
            catching("getStreams $videoId", attempts) { extract(videoId).also { cache[videoId] = it } }
        }

    /** @param attempts сколько раз пробовать, если YouTube просит доказать, что мы не бот */
    private suspend fun <T> catching(name: String, attempts: Int, block: suspend () -> T): Result<T> {
        for (attempt in 1..<attempts) {
            val result = catching(name, block)
            val isBotCheck = (result.exceptionOrNull() as? StreamException.SignInRequired)?.isBotCheck == true
            if (!isBotCheck) return result
            val pause = Random.nextLong(BOT_CHECK_PAUSE_MS.first, BOT_CHECK_PAUSE_MS.last + 1).milliseconds
            Log.w(YT_DLP_LOG_TAG, "$name: YouTube принял нас за бота, попытка $attempt/$attempts, следующая через $pause")
            delay(pause)
        }
        return catching(name, block)
    }

    private suspend fun <T> catching(name: String, block: suspend () -> T): Result<T> = try {
        if (!context.isOnline()) throw StreamException.NoNetwork()
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val details = ytDlpError(e.message.orEmpty())
        Log.e(YT_DLP_LOG_TAG, "$name: ${details ?: e.javaClass.simpleName}")
        val error = when {
            e is StreamException -> e
            details != null && isSignInError(details) -> StreamException.SignInRequired(isBotCheckError(details), e)
            // YouTube ответил, значит, сеть ни при чём
            details != null && isVideoGoneError(details) -> StreamException.VideoGone(details, e)
            !context.isOnline() -> StreamException.NoNetwork()
            else -> StreamException.Unavailable(details, e)
        }
        if (error is StreamException.SignInRequired) signInRequiredAt = TimeSource.Monotonic.markNow()
        Result.failure(error)
    }

    /** Общее для всех запусков: настройки сети, кеш и вход в аккаунт. Отмена корутины завершает процесс. */
    private suspend fun execute(
        url: String,
        onProgress: ((Float, Long, String) -> Unit)? = null,
        options: YoutubeDLRequest.() -> Unit
    ): String {
        ensureInitialized()
        updateInBackground()
        return processes.withPermit {
            cookies.withCopy { cookieFile ->
                val request = YoutubeDLRequest(url).apply {
                    addOption("--verbose") // подробности для Logcat, см. logOutput
                    addOption("--force-ipv4") // плеер тоже ходит только по IPv4, см. createMusicMediaSourceFactory
                    addOption("--socket-timeout", 15)
                    addOption("--retries", NETWORK_RETRIES)
                    addOption("--extractor-retries", NETWORK_RETRIES)
                    addOption("--retry-sleep", "http:$NETWORK_RETRY_PAUSE_SECONDS")
                    addOption("--retry-sleep", "extractor:$NETWORK_RETRY_PAUSE_SECONDS")
                    addOption("--cache-dir", File(context.cacheDir, "yt-dlp").absolutePath)
                    if (cookieFile != null) addOption("--cookies", cookieFile.absolutePath)
                    options()
                }
                Log.d(YT_DLP_LOG_TAG, "── $url: запуск, вход выполнен: ${cookieFile != null} ──")
                val start = TimeSource.Monotonic.markNow()
                val response = try {
                    runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, null, onProgress) }
                } catch (e: YoutubeDLException) {
                    logOutput(e.message.orEmpty())
                    Log.w(YT_DLP_LOG_TAG, "── $url: ошибка через ${start.elapsedNow()} ──")
                    throw e
                }
                logOutput(response.err)
                Log.d(YT_DLP_LOG_TAG, "── $url: готово за ${start.elapsedNow()} ──")
                response.out
            }
        }
    }

    /** Всё, что yt-dlp рассказал о своей работе: версия, клиенты YouTube и что ответил каждый из них. */
    private fun logOutput(stderr: String) = stderr.lineSequence().filter { it.isNotBlank() }.forEach { line ->
        // адрес пользователя есть в каждой ссылке на поток, а логами делятся
        Log.d(YT_DLP_LOG_TAG, line.replace(IP_IN_URL, "ip=скрыт"))
    }

    private fun cached(videoId: String): VideoStreams? =
        cache[videoId]?.takeIf { it.expiresAtMs - EXPIRY_MARGIN_MS > System.currentTimeMillis() }

    private suspend fun extract(videoId: String): VideoStreams {
        val output = execute(youTubeUrl(videoId)) {
            addOption("--dump-json")
            addOption("--no-playlist")
        }

        val info = json.decodeFromString(YtDlpInfo.serializer(), output)
        val audio = info.formats.bestAudio() ?: throw StreamException.Unavailable("нет подходящей аудиодорожки")
        return VideoStreams(
            audio = audio.toStreamSource(),
            video = info.formats.takeIf { !info.isStillImage }?.bestVideo()?.toStreamSource(),
            durationMs = info.duration?.let { (it * 1000).toLong() },
            expiresAtMs = expiresAtMs(audio.url.orEmpty(), System.currentTimeMillis())
        )
    }

    override suspend fun downloadAudio(
        videoId: String,
        directory: File,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = catching("downloadAudio $videoId", DOWNLOAD_ATTEMPTS) {
        execute(youTubeUrl(videoId), onProgress = { percent, _, line -> onProgress(parseDownloadProgress(percent, line)) }) {
            addOption("--no-playlist")
            addOption("--no-mtime")
            // без ffmpeg дорожку не склеить и не перепаковать, поэтому берём готовую
            addOption("--fixup", "never")
            addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
            addOption("-o", File(directory, "$AUDIO_FILE_NAME.%(ext)s").absolutePath)
        }
        directory.listFiles()?.firstOrNull { it.nameWithoutExtension == AUDIO_FILE_NAME && it.extension != "ytdl" }
            ?: throw StreamException.Unavailable("yt-dlp не создал файл")
    }

    override suspend fun getAlbum(url: String): Result<YouTubeAlbum> = catching("getAlbum $url", PLAY_ATTEMPTS) {
        val output = execute(url) {
            addOption("--flat-playlist")
            addOption("--dump-single-json")
        }
        json.decodeFromString(YtDlpPlaylist.serializer(), output).toAlbum()
            ?: throw StreamException.Unavailable("в альбоме нет треков")
    }

    override suspend fun getChannelAvatar(channelUrl: String): Result<String?> = catching("getChannelAvatar $channelUrl") {
        val output = execute(channelUrl) {
            addOption("--flat-playlist")
            // сам список видео не нужен
            addOption("--playlist-items", "0")
            addOption("--dump-single-json")
        }
        json.decodeFromString(YtDlpPlaylist.serializer(), output).avatarUrl()
    }

    override fun prefetch(videoId: String) {
        // YouTube просит войти: каждая попытка занимала бы полминуты и закончилась бы тем же
        val isBlocked = !cookies.isSignedIn.value && signInRequiredAt?.let { it.elapsedNow() < SIGN_IN_PAUSE } == true
        if (cached(videoId) == null && !isBlocked) scope.launch { getStreams(videoId, attempts = 1) }
    }

    override fun invalidate(videoId: String) {
        cache.remove(videoId)
    }

    override suspend fun getYtDlpVersion(): String? {
        version?.let { return it }
        return try {
            readVersion().also { version = it }
        } catch (e: IOException) {
            Log.e(YT_DLP_LOG_TAG, "yt-dlp не запускается: ${e.message}", e)
            null
        }
    }

    override suspend fun updateYtDlp(): Result<Boolean> = updateMutex.withLock {
        try {
            Log.d(YT_DLP_LOG_TAG, "── Обновление: начало ──")
            ensureInitialized()
            // повреждённый файл версию не назовёт, но заменить его всё равно нужно
            val currentVersion = getYtDlpVersion()
            val isUpdated = YtDlpUpdater(ytDlpBinary).update(currentVersion) { downloaded ->
                version = install(downloaded, currentVersion)
            }
            withContext(Dispatchers.IO) {
                updateMark.createNewFile()
                updateMark.setLastModified(System.currentTimeMillis())
            }
            if (isUpdated) {
                // у новой версии ссылки могут быть другими
                cache.clear()
            }
            Log.d(YT_DLP_LOG_TAG, "── Обновление: ${if (isUpdated) "установлена версия $version" else "уже последняя версия"} ──")
            Result.success(isUpdated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(YT_DLP_LOG_TAG, "── Обновление: не удалось, ${e.javaClass.simpleName}: ${e.message} ──", e)
            Result.failure(e)
        }
    }

    /** Как в Seal: YouTube меняется часто, и старая версия перестаёт работать. Текущий запуск обновления не ждёт. */
    private fun updateInBackground() {
        val sinceCheck = (System.currentTimeMillis() - updateMark.lastModified()).milliseconds
        val isTriedRecently = updateTriedAt?.let { it.elapsedNow() < UPDATE_RETRY_INTERVAL } == true
        if (sinceCheck < UPDATE_INTERVAL || isTriedRecently || updateMutex.isLocked) return
        updateTriedAt = TimeSource.Monotonic.markNow()
        scope.launch { updateYtDlp() }
    }

    /**
     * Python читает файл yt-dlp по ходу работы, поэтому заменять его можно, только когда ничего не запущено.
     * Новая версия может не подойти к Python из библиотеки: тогда возвращаем прежнюю.
     *
     * @return версия установленного файла
     */
    private suspend fun install(downloaded: File, currentVersion: String?): String = withoutProcesses {
        val previous = File(ytDlpBinary.path + ".old")
        withContext(Dispatchers.IO) {
            ytDlpBinary.copyTo(previous, overwrite = true)
            Files.move(
                downloaded.toPath(), ytDlpBinary.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE
            )
        }
        try {
            askVersion()
        } catch (e: StreamException.Engine) {
            Log.w(YT_DLP_LOG_TAG, "Новая версия не запускается, возвращаем прежнюю: ${currentVersion ?: "из приложения"}")
            withContext(Dispatchers.IO) {
                if (currentVersion != null) {
                    previous.copyTo(ytDlpBinary, overwrite = true)
                } else {
                    // прежняя тоже не запускалась
                    ytDlpBinary.delete()
                    YoutubeDL.init_ytdlp(context, requireNotNull(ytDlpBinary.parentFile))
                }
            }
            throw e
        } finally {
            previous.delete()
        }
    }

    /** Дождаться, пока yt-dlp закончит работу, и не запускать его, пока выполняется [block]. */
    private suspend fun <T> withoutProcesses(block: suspend () -> T): T {
        var acquired = 0
        try {
            repeat(MAX_PROCESSES) {
                processes.acquire()
                acquired++
            }
            return block()
        } finally {
            repeat(acquired) { processes.release() }
        }
    }

    private companion object {
        val IP_IN_URL = Regex("""(?<=[?&/])ip[=/][^&/\s"]+""")
    }
}
