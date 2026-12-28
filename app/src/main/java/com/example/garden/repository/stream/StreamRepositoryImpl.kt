package com.example.garden.repository.stream

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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

/** Каждый запуск yt-dlp это отдельный процесс Python: больше двух сразу телефону тяжело. */
private const val MAX_PROCESSES = 2

/** Запас, чтобы ссылка не протухла посреди трека */
private const val EXPIRY_MARGIN_MS = 10 * 60_000L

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
                if (!File(context.applicationInfo.nativeLibraryDir, PYTHON_LIBRARY).exists()) {
                    throw StreamException.Engine("в сборке нет $PYTHON_LIBRARY, нужен jniLibs.useLegacyPackaging = true")
                }
                try {
                    YoutubeDL.init(context)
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
        return try {
            processes.withPermit {
                runInterruptible(Dispatchers.IO) { YoutubeDL.execute(request, null, null).out.trim() }
            }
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
            Log.e("StreamRepository", "yt-dlp не запускается: ${e.message}", e)
            null
        }
    }

    override suspend fun updateYtDlp(): Result<Boolean> = updateMutex.withLock {
        try {
            ensureInitialized()
            // повреждённый файл версию не назовёт, но заменить его всё равно нужно
            val isUpdated = YtDlpUpdater(ytDlpBinary).update(currentVersion = getYtDlpVersion())
            if (isUpdated) {
                version = null
                version = checkUpdated()
                // у новой версии ссылки могут быть другими
                cache.clear()
            }
            Result.success(isUpdated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("StreamRepository", "Обновление yt-dlp: ${e.message}", e)
            Result.failure(e)
        }
    }

    /** Новая версия может не подойти к Python из библиотеки: тогда возвращаем ту, что была в приложении. */
    private suspend fun checkUpdated(): String = try {
        readVersion()
    } catch (e: StreamException.Engine) {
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
