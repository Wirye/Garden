package com.example.garden.repository.stream

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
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
import kotlin.time.TimeSource

/** Каждый запуск yt-dlp это отдельный процесс Python: больше двух сразу телефону тяжело. */
private const val MAX_PROCESSES = 2

/** Запас, чтобы ссылка не протухла посреди трека */
private const val EXPIRY_MARGIN_MS = 10 * 60_000L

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
    private val scope: CoroutineScope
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
            try {
                val streams = processes.withPermit { extract(videoId) }
                cache[videoId] = streams
                Result.success(streams)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("StreamRepository", "yt-dlp: ${e.message}")
                Result.failure(
                    when {
                        e is StreamException -> e
                        !isOnline() -> StreamException.NoNetwork()
                        else -> StreamException.Unavailable(e.message?.lineSequence()?.lastOrNull { it.isNotBlank() }, e)
                    }
                )
            }
        }

    private fun cached(videoId: String): VideoStreams? =
        cache[videoId]?.takeIf { it.expiresAtMs - EXPIRY_MARGIN_MS > System.currentTimeMillis() }

    private suspend fun extract(videoId: String): VideoStreams {
        if (!isOnline()) throw StreamException.NoNetwork()
        ensureInitialized()

        val request = YoutubeDLRequest(youTubeUrl(videoId)).apply {
            addOption("--dump-json")
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--socket-timeout", 15)
            addOption("--retries", 2)
            addOption("--cache-dir", File(context.cacheDir, "yt-dlp").absolutePath)
        }
        // отмена корутины прерывает поток, а библиотека в ответ завершает процесс
        val output = runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, null, null).out }

        val info = json.decodeFromString(YtDlpInfo.serializer(), output)
        val audio = info.formats.bestAudio() ?: throw StreamException.Unavailable("нет подходящей аудиодорожки")
        return VideoStreams(
            audio = audio.toStreamSource(),
            video = info.formats.bestVideo()?.toStreamSource(),
            durationMs = info.duration?.let { (it * 1000).toLong() },
            expiresAtMs = expiresAtMs(audio.url.orEmpty(), System.currentTimeMillis())
        )
    }

    override fun prefetch(videoId: String) {
        if (cached(videoId) == null) scope.launch { getStreams(videoId) }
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

    private fun isOnline(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork ?: return false) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
