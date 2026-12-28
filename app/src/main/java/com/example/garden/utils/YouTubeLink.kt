package com.example.garden.utils

import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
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

fun youTubeUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

fun LinkData?.youTubeVideoId(): String? = (this as? LinkData.Url)?.url?.youTubeVideoId()

/** Откуда брать звук: файл, ссылка на трек, а если их нет, ссылка на клип. */
fun ObjectData.Card.Music.audioLink(): LinkData? = when {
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
    else -> null
}

val ObjectData.Card.Music.isPlayable: Boolean
    get() = audioLink() != null

/** Веб-трек, у которого точно нет ссылки. Если ссылку ещё не искали, трек остаётся активным: она ищется по нажатию. */
val ObjectData.Card.isUnavailable: Boolean
    get() = this is ObjectData.Card.Music && id.isWebId() && isLinkChecked && !isPlayable
