package com.example.garden.repository.downloads

import android.util.Log
import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.ChapterPageInfo
import com.example.garden.database.entities.ChapterPageVariant
import com.example.garden.database.entities.DownloadEntity
import com.example.garden.database.entities.DownloadTarget
import com.example.garden.database.entities.EpisodeInfo
import com.example.garden.database.entities.EpisodeVariant
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.saved.SavedCardsRepository
import com.example.garden.repository.skipMarks.SkipMarksRepository
import com.example.garden.repository.skipMarks.toSkipMarks
import com.example.garden.repository.stream.StreamException
import com.example.garden.repository.stream.StreamRepository
import com.example.garden.utils.youTubeVideoId
import com.github.wirye.anilibriakt.AniLibriaClient
import com.github.wirye.mangaDexKt.MangaDexClient
import com.github.wirye.mangaDexKt.model.ImageQuality
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Лучшее качество, которое скачивается. Серия в 1080p занимает примерно вдвое больше, чем в 720p */
private const val MAX_VIDEO_HEIGHT = 1080

/** YouTube просит войти не каждый раз, поэтому пробуем ещё */
private const val SIGN_IN_ATTEMPTS = 5

/** Пауза между попытками, с каждой попыткой длиннее */
private val SIGN_IN_RETRY_PAUSE = 5.seconds

/** Скачивает одну загрузку и записывает результат в карточку. Откуда скачивать, решают тип ссылки и она сама. */
class DownloadProcessor(
    private val files: DownloadFiles,
    private val downloader: FileDownloader,
    private val objectRepository: ObjectRepository,
    private val savedCardsRepository: SavedCardsRepository,
    private val streamRepository: StreamRepository,
    private val skipMarksRepository: SkipMarksRepository,
    private val aniLibria: () -> AniLibriaClient,
    private val mangaDex: () -> MangaDexClient,
    private val getDurationMs: suspend (path: String) -> Long
) {
    suspend fun process(download: DownloadEntity, onProgress: (Float) -> Unit) {
        val directory = withContext(Dispatchers.IO) { files.tempDirectory(download.id) }
        when (val target = download.target) {
            is DownloadTarget.Episode -> saveEpisode(download, target, directory, onProgress)
            is DownloadTarget.Chapter -> saveChapter(download, target, directory, onProgress)
            is DownloadTarget.Track ->
                saveTrack(download, download.cardId, downloadFile(download.link, directory, onProgress))

            is DownloadTarget.AlbumTrack -> {
                val file = downloadFile(download.link, directory, onProgress)
                val trackId = savedCardsRepository.save(target.card)
                saveTrack(download, trackId, file)
                objectRepository.updateInfo(download.cardId) { album ->
                    (album as? ObjectData.Card.Album)?.takeIf { trackId !in it.songs }?.let { it.copy(songs = it.songs + trackId) }
                }
            }
        }
    }

    /** Один файл по ссылке: YouTube через yt-dlp, потоки HLS по сегментам, остальное как есть. */
    private suspend fun downloadFile(link: LinkData, directory: File, onProgress: (Float) -> Unit): File {
        val videoId = link.youTubeVideoId()
        return when {
            videoId != null -> downloadAudio(videoId, directory, onProgress)
            link is LinkData.Url -> downloadVideo(link.url, directory, onProgress)
            else -> throw IOException("Это нельзя скачать: $link")
        }
    }

    private suspend fun downloadAudio(videoId: String, directory: File, onProgress: (Float) -> Unit): File {
        for (attempt in 1..<SIGN_IN_ATTEMPTS) {
            val result = streamRepository.downloadAudio(videoId, directory, onProgress)
            if (result.exceptionOrNull() !is StreamException.SignInRequired) return result.getOrThrow()
            Log.w(DOWNLOADS_LOG_TAG, "YouTube просит войти: попытка $attempt/$SIGN_IN_ATTEMPTS")
            delay(SIGN_IN_RETRY_PAUSE * attempt)
        }
        return streamRepository.downloadAudio(videoId, directory, onProgress).getOrThrow()
    }

    private suspend fun downloadVideo(url: String, directory: File, onProgress: (Float) -> Unit): File {
        val path = url.substringBefore('?').substringBefore('#')
        if (path.endsWith(".m3u8", ignoreCase = true)) {
            return downloader.downloadHls(url, directory, MAX_VIDEO_HEIGHT, onProgress)
        }
        val extension = path.substringAfterLast('/').substringAfterLast('.', "").takeIf { it.length in 2..4 } ?: "mp4"
        return File(directory, "video.$extension").also { downloader.download(url, it, onProgress) }
    }

    // ───────────────────────────── аниме ─────────────────────────────

    private suspend fun saveEpisode(
        download: DownloadEntity,
        target: DownloadTarget.Episode,
        directory: File,
        onProgress: (Float) -> Unit
    ) {
        val link = download.link
        val web = (link as? LinkData.AniLibriaEpisode)?.let { aniLibria().releases.episodes.getEpisode(it.id).getOrThrow() }
        val file = if (web != null) {
            val url = listOf(web.hls1080, web.hls720, web.hls480).firstOrNull { !it.isNullOrBlank() }
                ?: throw IOException("У серии нет видео")
            downloadVideo(url, directory, onProgress)
        } else {
            downloadFile(link, directory, onProgress)
        }

        // плейлисту нужны сегменты, лежащие рядом, поэтому переезжает вся папка
        val isPlaylist = file.extension == "m3u8"
        val name = "episode_${target.position}_${download.id}"
        files.commit(
            source = if (isPlaylist) directory else file,
            cardId = download.cardId,
            name = if (isPlaylist) name else "$name.${file.extension}"
        ) { saved ->
            val localLink = LinkData.Device(if (isPlaylist) File(saved, file.name).path else saved.path)
            // у файла таймкоды те же, что были у серии в сети
            web?.toSkipMarks()?.let { skipMarksRepository.save(localLink, it) }
            objectRepository.updateInfo(download.cardId) { card ->
                (card as? ObjectData.Card.Anime)?.withEpisode(target, localLink)
            }
        }
    }

    // ───────────────────────────── манга ─────────────────────────────

    private suspend fun saveChapter(
        download: DownloadEntity,
        target: DownloadTarget.Chapter,
        directory: File,
        onProgress: (Float) -> Unit
    ) {
        val chapterId = (download.link as? LinkData.MangaDexChapter)?.id
            ?: throw IOException("Это нельзя скачать: ${download.link}")
        val reader = mangaDex().reader
        var pages = reader.getChapterPages(chapterId).getOrThrow()
        val names = pages.fileNames(ImageQuality.DATA)
        if (names.isEmpty()) throw IOException("В главе нет страниц: она открывается только на сайте переводчика")

        val pageFiles = names.mapIndexed { index, name ->
            File(directory, "%03d.%s".format(index + 1, name.substringAfterLast('.', "jpg")))
        }
        pageFiles.forEachIndexed { index, file ->
            if (!file.exists()) {
                // адрес сервера живёт 15 минут, а сам сервер может отвалиться раньше
                if (pages.isLikelyExpired) pages = reader.getChapterPages(chapterId).getOrThrow()
                val bytes = reader.downloadPage(pages, index, ImageQuality.DATA).getOrElse {
                    pages = reader.getChapterPages(chapterId).getOrThrow()
                    reader.downloadPage(pages, index, ImageQuality.DATA).getOrThrow()
                }
                withContext(Dispatchers.IO) {
                    val part = File(file.path + ".part")
                    part.writeBytes(bytes)
                    part.moveTo(file)
                }
            }
            onProgress((index + 1f) / names.size)
        }

        files.commit(
            source = directory,
            cardId = download.cardId,
            name = "chapter_${target.position}_${download.id}"
        ) { saved ->
            val paths = pageFiles.map { File(saved, it.name).path }
            objectRepository.updateInfo(download.cardId) { card ->
                (card as? ObjectData.Card.Manga)?.withChapter(target, paths)
            }
        }
    }

    // ───────────────────────────── музыка ─────────────────────────────

    private suspend fun saveTrack(download: DownloadEntity, trackId: Long, file: File) {
        val duration = getDurationMs(file.path).takeIf { it > 0L }
        files.commit(file, trackId, "audio_${download.id}.${file.extension}") { saved ->
            objectRepository.updateInfo(trackId) { card ->
                (card as? ObjectData.Card.Music)?.copy(
                    song = LinkData.Device(saved.path),
                    sourceLink = download.link,
                    durationMs = card.durationMs ?: duration
                )
            }
        }
        savedCardsRepository.match(trackId)
    }
}

/** Скачанный файл заменяет ту же озвучку, остальные озвучки серии остаются. */
fun ObjectData.Card.Anime.withEpisode(target: DownloadTarget.Episode, link: LinkData.Device): ObjectData.Card.Anime {
    val variant = EpisodeVariant(voice = target.voice, link = link)
    val old = episodesList.firstOrNull { it.position == target.position }
    val updated = old?.copy(variants = old.variants.filter { it.voice.name != target.voice.name } + variant)
        ?: EpisodeInfo(
            position = target.position,
            name = target.name,
            preview = target.preview,
            variants = listOf(variant)
        )
    return copy(episodesList = (episodesList.filter { it.position != target.position } + updated).sortedBy { it.position })
}

/** Читалка различает локальные переводы только по языку, поэтому на каждом языке хранится один. */
fun ObjectData.Card.Manga.withChapter(target: DownloadTarget.Chapter, paths: List<String>): ObjectData.Card.Manga {
    // нумерация на MangaDex может сдвинуться, поэтому номер главы важнее её места в списке
    val old = chaptersList.firstOrNull { it.number != null && it.number == target.number }
        ?: chaptersList.firstOrNull { it.number == null && it.position == target.position }

    val otherPages = old?.pages.orEmpty().map { page ->
        page.copy(variants = page.variants.filter { it.language != target.language })
    }.associateBy { it.position }
    val newPages = paths.mapIndexed { index, path ->
        index to ChapterPageVariant(target.language, target.group, ImageData.Device(path))
    }.toMap()
    val pages = (otherPages.keys + newPages.keys).sorted().mapNotNull { position ->
        val variants = otherPages[position]?.variants.orEmpty() + listOfNotNull(newPages[position])
        if (variants.isEmpty()) null else ChapterPageInfo(position = position, variants = variants)
    }

    val updated = old?.copy(pages = pages) ?: ChapterInfo(
        position = target.position,
        name = target.name,
        number = target.number,
        volume = target.volume,
        pages = pages
    )
    return copy(chaptersList = (chaptersList.filter { it != old } + updated).sortedBy { it.position })
}
