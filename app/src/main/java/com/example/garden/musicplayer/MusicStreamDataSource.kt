package com.example.garden.musicplayer

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import com.example.garden.repository.stream.StreamException
import com.example.garden.repository.stream.StreamRepository
import java.io.IOException
import kotlinx.coroutines.runBlocking

/** Читает дорожку YouTube через [MusicCache]. Прямую ссылку просит у yt-dlp, только если чего-то не хватает. */
@OptIn(UnstableApi::class)
class MusicStreamDataSource(
    private val musicCache: MusicCache,
    private val streamRepository: StreamRepository,
    http: DataSource
) : DataSource {

    private val source = CacheDataSource(musicCache.cache, http, CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Файл, который уже начали читать: продолжать можно только его же */
    private var openedKey: String? = null

    override fun open(dataSpec: DataSpec): Long {
        val videoId = dataSpec.uri.streamVideoId() ?: throw IOException("Неизвестный адрес: ${dataSpec.uri}")
        val kind = StreamKind.entries.first { it.id == dataSpec.uri.authority }

        val complete = musicCache.findComplete(kind, videoId)
        if (complete != null && (openedKey == null || openedKey == complete)) {
            openedKey = complete
            return source.open(dataSpec.buildUpon().setKey(complete).build())
        }

        // вызывается в потоке загрузки ExoPlayer, блокировать его можно
        val streams = runBlocking { streamRepository.getStreams(videoId) }.getOrThrow()
        val stream = when (kind) {
            StreamKind.Audio -> streams.audio
            StreamKind.Video -> streams.video ?: throw StreamException.Unavailable("нет видеодорожки")
        }
        val key = musicCache.getKey(kind, videoId, stream.formatId)
        if (openedKey != null && openedKey != key) throw IOException("Формат сменился: $openedKey, теперь $key")
        openedKey = key
        return source.open(
            dataSpec.buildUpon()
                .setKey(key)
                .setUri(stream.url)
                .setHttpRequestHeaders(dataSpec.httpRequestHeaders + stream.headers)
                .build()
        )
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = source.read(buffer, offset, length)

    override fun addTransferListener(transferListener: TransferListener) = source.addTransferListener(transferListener)

    override fun getUri(): Uri? = source.uri

    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders

    override fun close() = source.close()
}
