package com.example.garden.utils

import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import java.io.File
import java.net.URI

private val VIDEO_ID = Regex("""[A-Za-z0-9_-]{11}""")
private val YOUTUBE_HOSTS = setOf("youtube.com", "m.youtube.com", "music.youtube.com", "youtube-nocookie.com")

/** id видео из ссылки на YouTube или null: плейлисты, каналы и чужие сайты не подходят. */
fun String.youTubeVideoId(): String? {
    val text = trim()
    val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull() ?: return null
    if (uri.scheme != "http" && uri.scheme != "https") return null
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
    val id = when (host) {
        "youtu.be" -> segments.firstOrNull()
        in YOUTUBE_HOSTS -> when (segments.firstOrNull()) {
            "watch" -> uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
            "shorts", "embed", "live", "v" -> segments.getOrNull(1)
            else -> null
        }

        else -> null
    }
    return id?.takeIf { VIDEO_ID.matches(it) }
}

private val NOT_CHANNELS = setOf("watch", "shorts", "embed", "live", "v", "playlist", "results", "browse", "search", "feed")

/** Ссылка на канал в виде, который понимает yt-dlp, или null. */
fun String.youTubeChannelUrl(): String? {
    val uri = runCatching { URI(trim()) }.getOrNull() ?: return null
    if (uri.host?.lowercase()?.removePrefix("www.") !in YOUTUBE_HOSTS) return null
    val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
    val first = segments.firstOrNull() ?: return null
    val path = when {
        first in setOf("channel", "c", "user") -> "$first/${segments.getOrNull(1) ?: return null}"
        first in NOT_CHANNELS -> return null
        else -> first // @имя или старый короткий адрес
    }
    return "https://www.youtube.com/$path"
}

fun youTubeUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

fun LinkData?.youTubeVideoId(): String? = (this as? LinkData.Url)?.url?.youTubeVideoId()

private val PLAYLIST_HOSTS = YOUTUBE_HOSTS - "youtube-nocookie.com"

/** Ссылка на альбом YouTube Music или null. Обычные плейлисты не подходят: у альбомов id начинается с OLAK5uy_. */
fun String.youTubeAlbumUrl(): String? {
    val text = trim()
    val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull() ?: return null
    if (uri.host?.lowercase()?.removePrefix("www.") !in PLAYLIST_HOSTS) return null
    val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
    val list = uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("list=") }?.removePrefix("list=")
    return when {
        segments.firstOrNull() == "playlist" && list != null && list.startsWith("OLAK5uy_") ->
            "https://music.youtube.com/playlist?list=$list"

        segments.firstOrNull() == "browse" && segments.getOrNull(1)?.startsWith("MPRE") == true ->
            "https://music.youtube.com/browse/${segments[1]}"

        else -> null
    }
}

/** Скачанный файл могли удалить вместе с данными приложения. Для своих файлов это не проверяется: они не наши. */
private fun ObjectData.Card.Music.isDownloadLost(): Boolean =
    sourceLink != null && song is LinkData.Device && song.path.startsWith("/") && !File(song.path).exists()

/** Откуда брать звук: файл, ссылка на трек, а если их нет, ссылка на клип. */
fun ObjectData.Card.Music.audioLink(): LinkData? = when {
    isDownloadLost() -> sourceLink
    song is LinkData.Device && song.path.isNotBlank() -> song
    song.youTubeVideoId() != null -> song
    horizontalVideo.youTubeVideoId() != null -> horizontalVideo
    else -> null
}

/** Откуда брать картинку клипа: свой клип, а если его нет, та же ссылка, что и у звука. */
fun ObjectData.Card.Music.videoLink(): LinkData? = when {
    horizontalVideo is LinkData.Device && horizontalVideo.path.isNotBlank() -> horizontalVideo
    horizontalVideo.youTubeVideoId() != null -> horizontalVideo
    song.youTubeVideoId() != null -> song
    sourceLink.youTubeVideoId() != null -> sourceLink
    else -> null
}

val ObjectData.Card.Music.isPlayable: Boolean
    get() = audioLink() != null

/** Веб-трек, у которого точно нет ссылки. Если ссылку ещё не искали, трек остаётся активным: она ищется по нажатию. */
val ObjectData.Card.isUnavailable: Boolean
    get() = this is ObjectData.Card.Music && id.isWebId() && isLinkChecked && !isPlayable
