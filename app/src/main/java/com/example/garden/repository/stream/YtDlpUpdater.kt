package com.example.garden.repository.stream

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.time.Duration.Companion.seconds

/** Сколько раз пробовать обновить yt-dlp, если мешает сеть или сервер */
private const val MAX_ATTEMPTS = 5

/** Ночные сборки: исправления для YouTube попадают в них раньше, чем в обычные */
private const val RELEASES_URL = "https://github.com/yt-dlp/yt-dlp-nightly-builds/releases"
private const val BINARY_NAME = "yt-dlp"
private const val CHECKSUMS_NAME = "SHA2-256SUMS"

private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000

/** Сервер ответил, но не тем, чем нужно */
class HttpStatusException(val code: Int, url: String) : IOException("HTTP $code: $url")

/**
 * Обновление yt-dlp напрямую из релизов GitHub.
 *
 * Обновление из youtubedl-android не подходит: оно ходит в api.github.com, где без токена всего 60 запросов в час
 * на IP (за VPN и мобильным оператором их делят с другими), ждёт ответ без таймаута, не сверяет контрольную сумму
 * и удаляет старый файл раньше, чем записан новый.
 *
 * @param binary файл, который запускает youtubedl-android
 */
class YtDlpUpdater(
    private val binary: File,
    private val releasesUrl: String = RELEASES_URL
) {
    /**
     * @param install заменяет [binary] скачанным и проверенным файлом
     * @return true: установлена новая версия, false: [currentVersion] и есть последняя
     */
    suspend fun update(currentVersion: String?, install: suspend (File) -> Unit): Boolean {
        val downloaded = download(currentVersion) ?: return false
        try {
            install(downloaded)
            Log.d(YT_DLP_LOG_TAG, "4/4 файл заменён: $binary")
        } finally {
            downloaded.delete()
        }
        return true
    }

    /** @return null, если [currentVersion] и есть последняя */
    private suspend fun download(currentVersion: String?): File? {
        for (attempt in 1..MAX_ATTEMPTS) {
            Log.d(YT_DLP_LOG_TAG, "Попытка $attempt/$MAX_ATTEMPTS, сейчас стоит ${currentVersion ?: "неизвестная версия"}")
            try {
                return runInterruptible(Dispatchers.IO) { tryDownload(currentVersion) }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                Log.w(YT_DLP_LOG_TAG, "Попытка $attempt/$MAX_ATTEMPTS не удалась, ${e.javaClass.simpleName}: ${e.message}")
                if (attempt == MAX_ATTEMPTS || !e.isTransient()) throw e
            }
            delay(attempt.seconds)
        }
        error("цикл выше всегда завершается сам")
    }

    private fun IOException.isTransient(): Boolean =
        this !is HttpStatusException || code == 408 || code == 429 || code >= 500

    private fun tryDownload(currentVersion: String?): File? {
        val version = getLatestVersion()
        Log.d(YT_DLP_LOG_TAG, "1/4 последняя версия на GitHub: $version")
        if (version == currentVersion) return null

        val expected = getChecksum(version)
        Log.d(YT_DLP_LOG_TAG, "2/4 контрольная сумма получена: $expected")
        val downloaded = File(binary.parentFile, "$BINARY_NAME.new")
        try {
            val actual = download("$releasesUrl/download/$version/$BINARY_NAME", downloaded)
            Log.d(YT_DLP_LOG_TAG, "3/4 скачано ${downloaded.length()} байт, сумма ${if (actual == expected) "совпала" else "НЕ совпала"}")
            if (actual != expected) throw IOException("Контрольная сумма не совпала: $actual вместо $expected")
        } catch (e: Exception) {
            downloaded.delete()
            throw e
        }
        return downloaded
    }

    /** Ссылка latest перенаправляет на релиз, и его номер виден в новом адресе: API для этого не нужен. */
    private fun getLatestVersion(): String {
        val url = "$releasesUrl/latest/download/$CHECKSUMS_NAME"
        return request(url, followRedirects = false) { connection ->
            val location = connection.getHeaderField("Location")
            if (connection.responseCode !in 300..399 || location == null) {
                throw HttpStatusException(connection.responseCode, url)
            }
            VERSION_IN_URL.find(location)?.groupValues?.get(1)
                ?: throw IOException("Непонятный адрес релиза: $location")
        }
    }

    private fun getChecksum(version: String): String {
        val url = "$releasesUrl/download/$version/$CHECKSUMS_NAME"
        val sums = request(url) { it.inputStream.bufferedReader().readText() }
        return sums.lineSequence()
            .map { it.trim().split(WHITESPACE) }
            .firstOrNull { it.size == 2 && it[1] == BINARY_NAME }
            ?.first()?.lowercase()
            ?: throw IOException("В $CHECKSUMS_NAME нет $BINARY_NAME")
    }

    /** @return SHA-256 скачанного */
    private fun download(url: String, target: File): String = request(url) { connection ->
        val digest = MessageDigest.getInstance("SHA-256")
        target.parentFile?.mkdirs()
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    if (Thread.interrupted()) throw InterruptedException()
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun <T> request(url: String, followRedirects: Boolean = true, read: (HttpURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = followRedirects
            val code = connection.responseCode
            Log.d(YT_DLP_LOG_TAG, "GET $url → HTTP $code")
            if (code >= 400) throw HttpStatusException(code, url)
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        val VERSION_IN_URL = Regex("""/releases/download/([^/]+)/""")
        val WHITESPACE = Regex("""\s+\*?""")
    }
}
