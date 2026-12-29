package com.example.garden.repository.downloads

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.time.Duration.Companion.seconds
import java.util.concurrent.atomic.AtomicLong

private const val MAX_PARALLEL_PARTS = 4
private const val MAX_PART_ATTEMPTS = 4
private const val HTTP_RANGE_NOT_SATISFIABLE = 416
private const val BUFFER_SIZE = 64 * 1024
private val TIMEOUT = 20.seconds

class HttpStatusException(val status: Int, url: String) : IOException("HTTP $status: $url")

/** Обычные файлы и потоки HLS. Недокачанное остаётся на диске, и повторный вызов продолжает с того же места. */
class FileDownloader(private val userAgent: String) {

    suspend fun getText(url: String): String = withRetry { open(url).useStream { it.readBytes().decodeToString() } }

    /** @param onProgress не вызывается, если сервер не назвал размер */
    suspend fun download(url: String, target: File, onProgress: (DownloadProgress) -> Unit) = withRetry {
        val partFile = File(target.path + ".part")
        val connection = try {
            open(url, from = partFile.length())
        } catch (e: HttpStatusException) {
            // файл на сервере изменился, и продолжать начатое нельзя
            if (e.status != HTTP_RANGE_NOT_SATISFIABLE || !partFile.delete()) throw e
            open(url)
        }
        // сервер мог не понять Range и прислать файл с начала
        val isResumed = connection.responseCode == HttpURLConnection.HTTP_PARTIAL
        var done = if (isResumed) partFile.length() else 0L
        val total = connection.contentLengthLong.takeIf { it > 0L }?.plus(done)
        connection.useStream { input ->
            FileOutputStream(partFile, isResumed).use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    done += count
                    if (total != null) onProgress(DownloadProgress(done.toFloat() / total, total))
                }
            }
        }
        if (total != null && done != total) throw IOException("Файл скачан не полностью: $done из $total")
        partFile.moveTo(target)
    }

    /**
     * @param maxHeight качество, выше которого не брать
     * @return готовый файл или плейлист, если склеить сегменты в один файл нельзя
     */
    suspend fun downloadHls(url: String, directory: File, maxHeight: Int, onProgress: (DownloadProgress) -> Unit): File {
        var mediaUrl = url
        var text = getText(url)
        if (isHlsMaster(text)) {
            val variants = parseHlsMaster(text, url)
            val best = variants.filter { (it.height ?: 0) <= maxHeight }.maxByOrNull { it.bandwidth }
                ?: variants.minByOrNull { it.bandwidth }
                ?: throw HlsUnsupportedException("в плейлисте нет видео")
            mediaUrl = best.url
            text = getText(mediaUrl)
        }
        val media = parseHlsMedia(text, mediaUrl)
        val extension = if (media.init != null) "mp4" else "ts"

        val initFile = media.init?.let { File(directory, "init.$extension") }
        val files = List(media.segments.size) { File(directory, "segment_$it.$extension") }
        val parts = listOfNotNull(media.init) + media.segments.map { it.part }
        downloadParts(parts, listOfNotNull(initFile) + files, onProgress)

        if (!media.isJoinable) {
            return File(directory, "index.m3u8").apply {
                writeText(media.toLocalPlaylist(initFile?.name) { files[it].name })
            }
        }
        return withContext(Dispatchers.IO) {
            val joined = File(directory, "video.$extension")
            FileOutputStream(joined).use { output ->
                (listOfNotNull(initFile) + files).forEach { file ->
                    ensureActive()
                    file.inputStream().use { it.copyTo(output, BUFFER_SIZE) }
                }
            }
            (listOfNotNull(initFile) + files).forEach { it.delete() }
            joined
        }
    }

    private suspend fun downloadParts(parts: List<HlsPart>, files: List<File>, onProgress: (DownloadProgress) -> Unit) = coroutineScope {
        // один ключ обычно подходит ко всем сегментам
        val keys = parts.mapNotNull { it.key?.url }.distinct().associateWith { keyUrl ->
            withRetry { open(keyUrl).useStream { it.readBytes() } }
        }
        val slots = Semaphore(MAX_PARALLEL_PARTS)
        val finished = AtomicInteger()
        val bytes = AtomicLong()
        parts.mapIndexed { index, part ->
            async {
                slots.withPermit {
                    val file = files[index]
                    if (!file.exists()) {
                        withRetry {
                            val bytes = getBytes(part)
                            val temp = File(file.path + ".part")
                            temp.writeBytes(part.key?.let { bytes.decrypt(keys.getValue(it.url), it.iv) } ?: bytes)
                            temp.moveTo(file)
                        }
                    }
                    val size = bytes.addAndGet(file.length())
                    onProgress(DownloadProgress.ofParts(finished.incrementAndGet(), parts.size, size))
                }
            }
        }.awaitAll()
        Unit
    }

    private fun getBytes(part: HlsPart): ByteArray {
        val connection = open(part.url, from = part.range?.first ?: 0L, to = part.range?.last)
        // сервер мог не понять Range и прислать весь файл
        val isWhole = connection.responseCode != HttpURLConnection.HTTP_PARTIAL
        val bytes = connection.useStream { it.readBytes() }
        val range = part.range
        return if (range != null && isWhole) bytes.copyOfRange(range.first.toInt(), range.last.toInt() + 1) else bytes
    }

    /** Повторяются только временные сбои: 404 и подобное от повтора не исправится. */
    private suspend fun <T> withRetry(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        for (attempt in 1 until MAX_PART_ATTEMPTS) {
            try {
                return@withContext block()
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                val isTransient = e !is HttpStatusException || e.status == 408 || e.status == 429 || e.status >= 500
                if (!isTransient) throw e
                delay((attempt * attempt).seconds)
            }
        }
        block()
    }

    private fun open(url: String, from: Long = 0L, to: Long? = null): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT.inWholeMilliseconds.toInt()
        connection.readTimeout = TIMEOUT.inWholeMilliseconds.toInt()
        connection.setRequestProperty("User-Agent", userAgent)
        // сжатие мешает узнать размер
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (from > 0L || to != null) connection.setRequestProperty("Range", "bytes=$from-${to ?: ""}")
        try {
            val status = connection.responseCode
            if (status >= 400) throw HttpStatusException(status, url)
        } catch (e: IOException) {
            connection.disconnect()
            throw e
        }
        return connection
    }
}

private inline fun <T> HttpURLConnection.useStream(block: (InputStream) -> T): T = try {
    inputStream.use(block)
} finally {
    disconnect()
}

private fun ByteArray.decrypt(key: ByteArray, iv: ByteArray): ByteArray =
    Cipher.getInstance("AES/CBC/PKCS5Padding").run {
        init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        doFinal(this@decrypt)
    }

fun File.moveTo(target: File) {
    target.parentFile?.mkdirs()
    if (!renameTo(target)) throw IOException("Не удалось переместить $this в $target")
}
