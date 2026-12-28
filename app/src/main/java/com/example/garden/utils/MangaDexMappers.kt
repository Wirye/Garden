package com.example.garden.utils

import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.ChapterVariant
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.Genre
import com.example.garden.database.entities.GenreAge
import com.example.garden.database.entities.GenreEpisodes
import com.example.garden.database.entities.GenreYear
import com.example.garden.database.entities.GridGenreItem
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.PageType
import com.example.garden.database.entities.SavedIcons
import com.github.wirye.mangaDexKt.MangaDexClient
import com.github.wirye.mangaDexKt.model.Chapter
import com.github.wirye.mangaDexKt.model.CoverSize
import com.github.wirye.mangaDexKt.model.Manga
import com.github.wirye.mangaDexKt.model.artistNames
import com.github.wirye.mangaDexKt.model.authorNames
import com.github.wirye.mangaDexKt.model.coverUrl
import com.github.wirye.mangaDexKt.model.isReadableInMangaDex
import com.github.wirye.mangaDexKt.model.scanlationGroupNames
import kotlin.coroutines.cancellation.CancellationException

// ───────────────────────────── карточка ─────────────────────────────

/** UUID MangaDex → стабильный положительный Long (для id вида "Web_<long>"). */
fun String.mangaDexLongId(): Long = uuidToLongId()

private val tagToGenre: Map<String, Genre> = mapOf(
    "Action" to Genre.Action,
    "Adventure" to Genre.Adventures,
    "Comedy" to Genre.Comedy,
    "Drama" to Genre.Drama,
    "Fantasy" to Genre.Fantasy,
    "Horror" to Genre.Horrors,
    "Mystery" to Genre.Detective,
    "Psychological" to Genre.Psychological,
    "Romance" to Genre.Romance,
    "Sci-Fi" to Genre.ScienceFiction,
    "Slice of Life" to Genre.EverydayLife,
    "Thriller" to Genre.Thriller,
    "Isekai" to Genre.Isekai,
    "Martial Arts" to Genre.MartialArts,
    "School Life" to Genre.School,
    "Supernatural" to Genre.Supernatural,
    "Post-Apocalyptic" to Genre.PostApocalypse,
    "Magic" to Genre.Magic,
    "Harem" to Genre.Harem,
    "Girls' Love" to Genre.GirlsLove,
    "Demons" to Genre.Demons,
    "Superhero" to Genre.Superpower,
    "Music" to Genre.Music,
    "Video Games" to Genre.Games,
    "Ecchi" to Genre.Etty,
)

private fun Manga.toGenres(): List<GridGenreItem> {
    val a = attributes
    val result = mutableListOf<GridGenreItem>()

    when (a.contentRating) {
        "suggestive" -> result += GenreAge(age = 16)
        "erotica", "pornographic" -> result += GenreAge(age = 18)
    }
    a.year?.let { result += GenreYear(year = it) }
    result += GenreEpisodes()

    when (a.publicationDemographic) {
        "shounen" -> result += Genre.Shonen
        "shoujo" -> result += Genre.Shoujo
        "seinen" -> result += Genre.Seinen
    }
    a.tags.mapNotNullTo(result) { tag -> tag.attributes.name["en"]?.let(tagToGenre::get) }
    return result.distinct()
}

/** Название на языке системы. Перевод часто лежит только среди альтернативных названий. */
private fun Manga.preferredTitle(): String {
    val main = attributes.title.values
    val all = listOf(main) + attributes.altTitles.map { it.values }
    val language = pickLanguage(all.flatMap { it.keys })
    return (language?.let { code -> all.firstNotNullOfOrNull { it[code]?.takeIf(String::isNotBlank) } }
        ?: main.values.firstOrNull { it.isNotBlank() }
        ?: all.firstNotNullOfOrNull { titles -> titles.values.firstOrNull { it.isNotBlank() } })
        .orEmpty()
}

/** Описание на языке системы, а если его нет, английское или любое другое */
private fun Manga.preferredDescription(): String {
    val descriptions = attributes.description.values.filterValues { it.isNotBlank() }
    val language = pickLanguage(descriptions.keys)
    return (language?.let { descriptions[it] } ?: descriptions["en"] ?: descriptions.values.firstOrNull()).orEmpty()
}

/** Аналог Release.toObjectEntity для AniLibria. */
fun Manga.toObjectEntity(
    position: Int,
    sourceType: EntitySourceType = EntitySourceType.Web,
): ObjectEntity {
    val title = preferredTitle()
    val card = ObjectData.Card.Manga(
        name = title,
        author = (authorNames + artistNames).distinct().firstOrNull().orEmpty(),
        image = coverUrl(CoverSize.W512)?.let { ImageData.Url(it) }
            ?: ImageData.Resource(SavedIcons.INFO_ICO),
        genre = toGenres(),
        description = preferredDescription(),
        mangadexCardId = id,
    )
    return ObjectEntity(
        id = id.mangaDexLongId(),
        parentId = null,
        source = sourceType,
        page = PageType.Manga,
        position = position,
        elementType = ElementType.MangaCard,
        link = LinkData.Self,
        isUserCreated = false,
        name = title,
        externalId = id,
        info = card,
    )
}

fun Manga.toMangaCard(position: Int = 0): ObjectData.Card.Manga =
    toObjectEntity(position).let { it.info.injectLocalObjectEntityData(it) as ObjectData.Card.Manga }

// ───────────────────────────── главы ─────────────────────────────

private const val FEED_PAGE_SIZE = 500

/** Дальше этого MangaDex страницы не отдаёт */
private const val FEED_MAX_OFFSET = 10_000

/** Все главы манги на всех языках: перевод выбирает пользователь. */
suspend fun MangaDexClient.getAllChapters(mangaId: String): Result<List<Chapter>> = try {
    val all = mutableListOf<Chapter>()
    var offset = 0
    while (true) {
        val page = chapter.getMangaFeed(
            mangaId = mangaId,
            limit = FEED_PAGE_SIZE,
            offset = offset,
        ).getOrThrow()
        all += page.items
        offset += page.items.size
        if (!page.hasMore || page.items.isEmpty() || offset + FEED_PAGE_SIZE > FEED_MAX_OFFSET) break
    }
    Result.success(all)
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}

/**
 * Склеивает главы MangaDex с локальными (аналог Episode.toEpisodeInfo):
 *  - одна ChapterInfo = один номер главы, переводы (язык + команда) лежат в variants;
 *  - прогресс и локальные страницы берутся из сохранённой главы с тем же номером
 *    (или с той же позицией, если номера у локальной главы нет);
 *  - локальные главы, которых нет на MangaDex, добавляются в конец.
 *  - среди переводов первым стоит язык системы, остальные по алфавиту.
 * Возвращает список по возрастанию.
 */
fun List<Chapter>.toChapterInfos(local: List<ChapterInfo>): List<ChapterInfo> {
    val systemLanguage = pickLanguage(mapNotNull { it.attributes.translatedLanguage }.distinct())
    val groups = this
        .filter { it.isReadableInMangaDex }
        .sortedWith(
            compareBy<Chapter> { it.attributes.chapter?.toFloatOrNull() ?: Float.MAX_VALUE }
                .thenByDescending { it.attributes.translatedLanguage == systemLanguage }
                .thenBy { it.attributes.translatedLanguage.orEmpty() }
        )
        .groupBy { it.attributes.chapter.orEmpty() } // LinkedHashMap — порядок сохраняется

    val used = mutableSetOf<ChapterInfo>()
    val web = groups.entries.mapIndexed { index, (number, chapters) ->
        val position = index + 1
        val num = number.ifEmpty { null }
        val saved = local.firstOrNull { it.number != null && it.number == num }
            ?: local.firstOrNull { it.number == null && it.position == position }
        saved?.let(used::add)

        ChapterInfo(
            position = position,
            name = chapters.firstNotNullOfOrNull { it.attributes.title?.takeIf(String::isNotBlank) }
                ?: saved?.name.orEmpty(),
            pages = saved?.pages.orEmpty(),
            number = num,
            volume = chapters.firstNotNullOfOrNull { it.attributes.volume },
            positionPr = saved?.positionPr ?: 0f,
            read = saved?.read ?: false,
            variants = chapters.map { ch ->
                ChapterVariant(
                    language = ch.attributes.translatedLanguage ?: "?",
                    group = ch.scanlationGroupNames.joinToString().ifBlank { "MangaDex" },
                    link = LinkData.MangaDexChapter(ch.id),
                )
            },
        )
    }

    val extraLocal = local
        .filter { it !in used && it.pages.isNotEmpty() && it.position > web.size }
        .sortedBy { it.position }

    return web + extraLocal
}

/**
 * Что сохранять в БД: без web-ссылок (они протухают и всегда приходят заново),
 * но с прогрессом — у MangaDex нет аккаунта, поэтому прогресс web-глав хранится локально.
 */
fun List<ChapterInfo>.forStorage(): List<ChapterInfo> =
    map { it.copy(variants = it.variants.filter { v -> v.link !is LinkData.MangaDexChapter }) }
        .filter { it.pages.isNotEmpty() || it.variants.isNotEmpty() || it.read || it.positionPr > 0f }
