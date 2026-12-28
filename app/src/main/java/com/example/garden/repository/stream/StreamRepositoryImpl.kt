package com.example.garden.repository.stream

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.garden.utils.isOnline
import com.example.garden.utils.youTubeUrl
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** Каждый запуск yt-dlp это отдельный процесс Python: больше двух сразу телефону тяжело. */
private const val MAX_PROCESSES = 2

/** Запас, чтобы ссылка не протухла посреди трека */
private const val EXPIRY_MARGIN_MS = 10 * 60_000L

/** Начало ошибок «Sign in to confirm you’re not a bot» и «Sign in to confirm your age» */
private const val SIGN_IN_ERROR = "Sign in to confirm"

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
        val request = YoutubeDLRequest(emptyList<String>()).addOption("--version")
        Log.d(YT_DLP_LOG_TAG, "Спрашиваем версию у самого yt-dlp")
        val start = TimeSource.Monotonic.markNow()
        return try {
            processes.withPermit {
                runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, null, null).out.trim() }
            }.also { Log.d(YT_DLP_LOG_TAG, "Версия $it, ответ за ${start.elapsedNow()}") }
        } catch (e: YoutubeDLException) {
            throw StreamException.Engine(e.message?.lineSequence()?.lastOrNull { it.isNotBlank() }, e)
        }
    }

    override suspend fun getStreams(videoId: String): Result<VideoStreams> =
        locks.getOrPut(videoId) { Mutex() }.withLock {
            cached(videoId)?.let { return@withLock Result.success(it) }
            catching("getStreams $videoId") { extract(videoId).also { cache[videoId] = it } }
        }

    private suspend fun <T> catching(name: String, block: suspend () -> T): Result<T> = try {
        if (!context.isOnline()) throw StreamException.NoNetwork()
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(YT_DLP_LOG_TAG, "$name: ${e.message}")
        val details = e.message?.lineSequence()?.lastOrNull { it.isNotBlank() }
        val error = when {
            e is StreamException -> e
            SIGN_IN_ERROR in e.message.orEmpty() -> StreamException.SignInRequired(e)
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
        return processes.withPermit {
            cookies.withCopy { cookieFile ->
                val request = YoutubeDLRequest(url).apply {
                    addOption("--no-warnings")
                    addOption("--socket-timeout", 15)
                    addOption("--retries", 2)
                    addOption("--cache-dir", File(context.cacheDir, "yt-dlp").absolutePath)
                    if (cookieFile != null) addOption("--cookies", cookieFile.absolutePath)
                    options()
                }
                val start = TimeSource.Monotonic.markNow()
                val output = runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, null, onProgress).out }
                Log.d(YT_DLP_LOG_TAG, "$url: готово за ${start.elapsedNow()}, вход выполнен: ${cookieFile != null}")
                output
            }
        }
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
        onProgress: (Float) -> Unit
    ): Result<File> = catching("downloadAudio $videoId") {
        execute(youTubeUrl(videoId), onProgress = { percent, _, _ -> onProgress((percent / 100f).coerceIn(0f, 1f)) }) {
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

    override suspend fun getAlbum(url: String): Result<YouTubeAlbum> = catching("getAlbum $url") {
        val output = execute(url) {
            addOption("--flat-playlist")
            addOption("--dump-single-json")
        }
        json.decodeFromString(YtDlpPlaylist.serializer(), output).toAlbum()
            ?: throw StreamException.Unavailable("в альбоме нет треков")
    }

    override fun prefetch(videoId: String) {
        // YouTube просит войти: каждая попытка занимала бы полминуты и закончилась бы тем же
        val isBlocked = !cookies.isSignedIn.value && signInRequiredAt?.let { it.elapsedNow() < SIGN_IN_PAUSE } == true
        if (cached(videoId) == null && !isBlocked) scope.launch { getStreams(videoId) }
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
            val isUpdated = YtDlpUpdater(ytDlpBinary).update(currentVersion = getYtDlpVersion())
            if (isUpdated) {
                version = null
                version = checkUpdated()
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

    /** Новая версия может не подойти к Python из библиотеки: тогда возвращаем ту, что была в приложении. */
    private suspend fun checkUpdated(): String = try {
        readVersion()
    } catch (e: StreamException.Engine) {
        Log.w(YT_DLP_LOG_TAG, "Новая версия не запускается, возвращаем ту, что была в приложении")
        withContext(Dispatchers.IO) {
            ytDlpBinary.delete()
            YoutubeDL.init_ytdlp(context, requireNotNull(ytDlpBinary.parentFile))
        }
        throw e
    }
}
