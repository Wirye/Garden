package com.example.garden.repository.downloads

import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.ChapterVariant
import com.example.garden.database.entities.DownloadTarget
import com.example.garden.database.entities.EpisodeInfo
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.repository.trackLinks.TrackLinkRepository
import com.example.garden.ui.utils.toEpisodeInfo
import com.example.garden.utils.audioLink
import com.example.garden.utils.getAllChapters
import com.example.garden.utils.toChapterInfos
import com.github.wirye.anilibriakt.AniLibriaClient
import com.github.wirye.mangaDexKt.MangaDexClient

/** Перевод на выбор: язык и команда. Без команды подходит любая */
data class TranslationOption(val language: String, val group: String?, val chaptersCount: Int)

/** @param link null, если ссылку не нашли */
data class TrackToDownload(val card: ObjectData.Card.Music, val link: LinkData?)

/** Скачать можно всё, кроме того, что уже лежит на устройстве. */
val LinkData.isDownloadable: Boolean
    get() = this is LinkData.AniLibriaEpisode || this is LinkData.MangaDexChapter || this is LinkData.Url

fun EpisodeInfo.toDownloadRequest(): DownloadRequest? {
    // скачанная озвучка заменяет такую же из сети, поэтому серия с ней сюда больше не попадает
    val variant = variants.firstOrNull { it.link.isDownloadable } ?: return null
    return DownloadRequest(
        link = variant.link,
        target = DownloadTarget.Episode(position = position, name = name, preview = preview, voice = variant.voice)
    )
}

fun ChapterInfo.toDownloadRequest(variant: ChapterVariant): DownloadRequest = DownloadRequest(
    link = variant.link,
    target = DownloadTarget.Chapter(
        position = position,
        name = name,
        number = number,
        volume = volume,
        language = variant.language,
        group = variant.group
    )
)

/** Переводы, которых ещё нет на устройстве. Локальные главы различаются только языком. */
fun ChapterInfo.downloadableVariants(): List<ChapterVariant> {
    val saved = pages.flatMap { page -> page.variants.map { it.language } }.toSet()
    return variants.filter { it.link.isDownloadable && it.language !in saved }
}

/** Сначала языки целиком, за каждым его команды, если их несколько. */
fun List<ChapterInfo>.translationOptions(): List<TranslationOption> {
    val variants = flatMap { chapter -> chapter.downloadableVariants().map { chapter.position to it } }
    return variants.groupBy { (_, variant) -> variant.language }.flatMap { (language, items) ->
        val groups = items.groupBy { (_, variant) -> variant.group }
            .map { (group, chapters) -> TranslationOption(language, group, chapters.distinctBy { it.first }.size) }
            .sortedByDescending { it.chaptersCount }
        val any = TranslationOption(language, group = null, chaptersCount = items.distinctBy { it.first }.size)
        if (groups.size == 1) groups else listOf(any) + groups
    }
}

fun List<ChapterInfo>.toDownloadRequests(option: TranslationOption): List<DownloadRequest> = mapNotNull { chapter ->
    chapter.downloadableVariants()
        .firstOrNull { it.language == option.language && (option.group == null || it.group == option.group) }
        ?.let { chapter.toDownloadRequest(it) }
}

/** Составляет список того, что есть в сети у карточки целиком. */
class DownloadPlanner(
    private val trackLinks: TrackLinkRepository,
    private val aniLibria: () -> AniLibriaClient,
    private val mangaDex: () -> MangaDexClient,
    /** Треки альбома: локальные вместе с веб */
    private val getAlbumTracks: suspend (ObjectData.Card.Album) -> List<ObjectData.Card.Music>
) {
    suspend fun getEpisodes(card: ObjectData.Card.Anime): Result<List<EpisodeInfo>> {
        val releaseId = card.anilibriaCardId ?: card.externalId?.toLongOrNull() ?: return Result.success(card.episodesList)
        return aniLibria().releases.getRelease(releaseId).map { release ->
            val web = release.episodes.orEmpty()
            web.mapIndexed { index, episode -> episode.toEpisodeInfo(index + 1, card.episodesList) } +
                    card.episodesList.filter { it.position > web.size }
        }
    }

    suspend fun getChapters(card: ObjectData.Card.Manga): Result<List<ChapterInfo>> {
        val mangaId = card.mangadexCardId ?: card.externalId ?: return Result.success(emptyList())
        return mangaDex().getAllChapters(mangaId).map { it.toChapterInfos(card.chaptersList) }
    }

    suspend fun getTracks(card: ObjectData.Card.Album): Result<List<TrackToDownload>> = runCatching {
        getAlbumTracks(card).filter { it.audioLink() !is LinkData.Device }.map { findLink(it).getOrThrow() }
    }

    /** Ссылка трека или, если её нет, та, что указал пользователь или нашлась в MusicBrainz */
    suspend fun findLink(card: ObjectData.Card.Music): Result<TrackToDownload> {
        trackLinks.withKnownLink(card).audioLink()?.let { return Result.success(TrackToDownload(card, it)) }
        val mbid = card.externalId?.takeIf { !card.isLinkChecked } ?: return Result.success(TrackToDownload(card, null))
        return trackLinks.find(mbid).map { url -> TrackToDownload(card, url?.let { LinkData.Url(it) }) }
    }
}
