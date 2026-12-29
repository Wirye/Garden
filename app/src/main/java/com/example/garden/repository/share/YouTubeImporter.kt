package com.example.garden.repository.share

import com.example.garden.R
import com.example.garden.database.entities.DownloadTarget
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.repository.downloads.DownloadRepository
import com.example.garden.repository.downloads.DownloadRequest
import com.example.garden.repository.downloads.FileDownloader
import com.example.garden.repository.saved.SavedCardsRepository
import com.example.garden.repository.stream.StreamException
import com.example.garden.repository.stream.StreamRepository
import com.example.garden.repository.stream.YouTubeAlbum
import com.example.garden.repository.stream.YouTubeTrack
import com.example.garden.repository.stream.withoutTopic
import com.example.garden.utils.UserMessages
import com.example.garden.utils.audioLink
import com.example.garden.utils.youTubeAlbumUrl
import com.example.garden.utils.youTubeUrl
import com.example.garden.utils.youTubeVideoId
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URLEncoder

/** Короткое описание видео: в отличие от yt-dlp, приходит сразу */
@Serializable
private data class OEmbed(
    val title: String? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null
)

private val LINK = Regex("""https?://\S+""")

/** «Поделиться» из YouTube: карточка сразу появляется в «Сохранённом», а файлы скачивает DownloadWorker. */
class YouTubeImporter(
    private val streamRepository: StreamRepository,
    private val savedCardsRepository: SavedCardsRepository,
    private val downloadRepository: DownloadRepository,
    private val downloader: FileDownloader,
    private val messages: UserMessages
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** @param text то, чем поделились: кроме ссылки там может быть и название */
    suspend fun import(text: String) {
        val links = LINK.findAll(text).map { it.value }.toList().ifEmpty { listOf(text) }
        val albumUrl = links.firstNotNullOfOrNull { it.youTubeAlbumUrl() }
        val videoId = links.firstNotNullOfOrNull { it.youTubeVideoId() }
        if (albumUrl == null && videoId == null) {
            messages.show(R.string.shareNotYouTube)
            return
        }

        messages.show(R.string.shareStarted)
        try {
            if (videoId != null) importTrack(videoId) else importAlbum(requireNotNull(albumUrl))
            messages.show(R.string.shareSaved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            messages.show(
                when (e) {
                    is StreamException.NoNetwork -> R.string.musicErrorNoNetwork
                    is StreamException.SignInRequired -> R.string.musicErrorSignIn
                    is StreamException.VideoGone -> R.string.musicErrorUnavailable
                    else -> R.string.shareFailed
                }
            )
        }
    }

    private suspend fun importTrack(videoId: String) {
        val url = youTubeUrl(videoId)
        val response = downloader.getText(
            "https://www.youtube.com/oembed?format=json&url=${URLEncoder.encode(url, "UTF-8")}"
        )
        val info = json.decodeFromString(OEmbed.serializer(), response)
        val card = ObjectData.Card.Music(
            name = info.title.orEmpty(),
            authors = listOfNotNull(info.authorName?.withoutTopic()?.ifEmpty { null }),
            image = ImageData.Url(info.thumbnailUrl.orEmpty()),
            song = LinkData.Url(url)
        )
        val id = savedCardsRepository.save(card)
        // тот же трек уже могли сохранить и скачать раньше
        val saved = savedCardsRepository.findLocal(card) as? ObjectData.Card.Music
        if (saved?.audioLink() is LinkData.Device) return
        downloadRepository.enqueue(
            cardId = id,
            elementType = ElementType.MusicCard,
            title = card.name,
            requests = listOf(DownloadRequest(LinkData.Url(url), DownloadTarget.Track))
        )
    }

    private suspend fun importAlbum(url: String) {
        val album = streamRepository.getAlbum(url).getOrThrow()
        val id = savedCardsRepository.save(album.toCard())
        downloadRepository.enqueue(
            cardId = id,
            elementType = ElementType.AlbumCard,
            title = album.title,
            requests = album.tracks.map { track ->
                val card = track.toCard(album)
                DownloadRequest(requireNotNull(card.song), DownloadTarget.AlbumTrack(card))
            }
        )
    }

    private fun YouTubeAlbum.toCard() = ObjectData.Card.Album(
        name = title,
        author = author,
        authors = listOf(author).filter { it.isNotEmpty() },
        image = ImageData.Url(imageUrl.orEmpty())
    )

    private fun YouTubeTrack.toCard(album: YouTubeAlbum) = ObjectData.Card.Music(
        name = title,
        authors = listOf(author.ifEmpty { album.author }).filter { it.isNotEmpty() },
        image = ImageData.Url(album.imageUrl.orEmpty()),
        song = LinkData.Url(youTubeUrl(videoId)),
        durationMs = durationMs
    )
}
