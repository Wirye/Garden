package com.example.garden.musicplayer

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.repository.queue.QueueEntry
import com.example.garden.repository.stream.StreamRepository
import com.example.garden.utils.audioLink
import com.example.garden.utils.videoLink
import com.example.garden.utils.youTubeVideoId
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import okhttp3.Dns
import okhttp3.OkHttpClient

private const val STREAM_SCHEME = "gardenstream"

/**
 * Ссылка на поток выдаётся на тот IP, с которого её запросили, а yt-dlp работает только по IPv4 (--force-ipv4).
 * Если плеер придёт за ней по IPv6, YouTube может ответить 403.
 */
private val ipv4Client by lazy {
    OkHttpClient.Builder()
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                Dns.SYSTEM.lookup(hostname).let { all -> all.filterIsInstance<Inet4Address>().ifEmpty { all } }
        })
        .build()
}

/**
 * В плеер попадает не прямая ссылка, а gardenstream://audio/<id видео>: настоящий адрес получается в момент открытия.
 * Поэтому очередь может лежать в плеере сколько угодно, а следующий трек ExoPlayer предзагружает сам.
 */
@OptIn(UnstableApi::class)
fun createMusicMediaSourceFactory(
    context: Context,
    streamRepository: StreamRepository,
    musicCache: MusicCache
): MediaSource.Factory {
    val http = OkHttpDataSource.Factory(ipv4Client)
    // свои файлы DefaultDataSource читает сам, а gardenstream:// отдаёт сюда
    val dataSources = DefaultDataSource.Factory(context) {
        MusicStreamDataSource(musicCache, streamRepository, ChunkedDataSource(http.createDataSource()))
    }
    return DefaultMediaSourceFactory(context).setDataSourceFactory(dataSources)
}

private fun streamUri(kind: StreamKind, videoId: String): Uri =
    Uri.Builder().scheme(STREAM_SCHEME).authority(kind.id).appendPath(videoId).build()

/** id видео, если адрес ведёт на поток YouTube. */
fun Uri.streamVideoId(): String? = lastPathSegment.takeIf { scheme == STREAM_SCHEME }

fun ObjectData.Card.Music.audioUri(): Uri? = audioLink().toUri(StreamKind.Audio)

fun ObjectData.Card.Music.videoUri(): Uri? = videoLink().toUri(StreamKind.Video)

private fun LinkData?.toUri(kind: StreamKind): Uri? = when (this) {
    is LinkData.Device -> deviceUri(path)
    is LinkData.Url -> youTubeVideoId()?.let { streamUri(kind, it) }
    else -> null
}

fun QueueEntry.toMediaItem(): MediaItem? {
    val uri = card.audioUri() ?: return null
    val metadata = MediaMetadata.Builder()
        .setTitle(card.name)
        .setArtist(card.artistNames().joinToString(", "))
        .setArtworkUri(card.image.toUriOrNull())
        .setIsPlayable(true)
        .build()

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(metadata)
        .build()
}

private fun ImageData.toUriOrNull(): Uri? = when (this) {
    is ImageData.Device -> deviceUri(path)
    is ImageData.Url -> url.takeIf { it.isNotBlank() }?.toUri()
    is ImageData.Resource -> null
}

private fun deviceUri(path: String): Uri =
    if (path.startsWith("/")) Uri.fromFile(File(path)) else path.toUri()
