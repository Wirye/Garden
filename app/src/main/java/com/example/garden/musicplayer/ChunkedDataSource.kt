package com.example.garden.musicplayer

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/** Такими же частями файлы скачивает yt-dlp */
private const val CHUNK_SIZE = 10L shl 20

/**
 * Читает файл частями по [CHUNK_SIZE]: запрос на весь файл сразу YouTube может отдавать
 * медленно, и видео после каждой перемотки загружалось бы долго.
 */
@OptIn(UnstableApi::class)
class ChunkedDataSource(private val upstream: DataSource) : DataSource {

    private var spec: DataSpec? = null
    private var position = 0L

    /** Где закончить чтение. Если размер неизвестен, файл читается одним запросом */
    private var end = C.LENGTH_UNSET.toLong()
    private var chunkEnd = 0L

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        val requestedEnd = if (dataSpec.length == C.LENGTH_UNSET.toLong()) Long.MAX_VALUE else position + dataSpec.length
        if (requestedEnd - position <= CHUNK_SIZE) return openWhole(dataSpec)

        upstream.open(dataSpec.part(position, CHUNK_SIZE))
        val fileSize = fileSize() ?: run {
            upstream.close()
            return openWhole(dataSpec)
        }
        end = minOf(requestedEnd, fileSize)
        chunkEnd = minOf(position + CHUNK_SIZE, end)
        return end - position
    }

    private fun openWhole(dataSpec: DataSpec): Long {
        end = C.LENGTH_UNSET.toLong()
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (end == C.LENGTH_UNSET.toLong()) return upstream.read(buffer, offset, length)
        if (length == 0) return 0
        if (position >= end) return C.RESULT_END_OF_INPUT
        if (position >= chunkEnd) openNextChunk()

        val read = upstream.read(buffer, offset, minOf(length.toLong(), chunkEnd - position).toInt())
        if (read != C.RESULT_END_OF_INPUT) position += read
        return read
    }

    private fun openNextChunk() {
        upstream.close()
        val size = minOf(CHUNK_SIZE, end - position)
        upstream.open(requireNotNull(spec).part(position, size))
        chunkEnd = position + size
    }

    /** Content-Range: bytes 0-10485759/52428800 */
    private fun fileSize(): Long? = upstream.responseHeaders.entries
        .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
        ?.value?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull()

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()
}

@OptIn(UnstableApi::class)
private fun DataSpec.part(position: Long, length: Long): DataSpec =
    buildUpon().setPosition(position).setLength(length).build()
