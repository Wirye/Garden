package com.example.garden.utils

import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.GridGenreItem
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.MusicGenre
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.PageType
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.format
import com.example.garden.musicplayer.formatArtistRef
import com.example.garden.utils.matching.NameVariant
import com.example.garden.utils.matching.pickReadableName
import com.github.wirye.listenBrainzkt.model.RecordingMetadata
import com.github.wirye.listenBrainzkt.model.TopRecording
import com.github.wirye.listenBrainzkt.model.TopReleaseGroup
import com.github.wirye.listenBrainzkt.model.coverArtUrl
import com.github.wirye.musicBrainzkt.model.Artist
import com.github.wirye.musicBrainzkt.model.ArtistCreditObject
import com.github.wirye.musicBrainzkt.model.CoverArtSize
import com.github.wirye.musicBrainzkt.model.MbAlias
import com.github.wirye.musicBrainzkt.model.MbRelation
import com.github.wirye.musicBrainzkt.model.Recording
import com.github.wirye.musicBrainzkt.model.Release
import com.github.wirye.musicBrainzkt.model.ReleaseGroup
import com.github.wirye.musicBrainzkt.model.coverArtUrl

private const val OFFICIAL = "Official"
private const val SINGLE = "Single"
private const val MUSIC_VIDEO = "music video"
private const val YOUTUBE = "youtube"

// ───────────────────────────── имена ─────────────────────────────

private fun List<MbAlias>?.toNameVariants(): List<NameVariant> =
    this?.sortedByDescending { it.primary == true }
        ?.mapNotNull { alias -> alias.name?.let { NameVariant(it, alias.locale) } }
        .orEmpty()

/** Имя латиницей или кириллицей, если оно есть у MusicBrainz. */
val Artist.readableName: String
    get() = pickReadableName(name.orEmpty(), aliases.toNameVariants(), sortName)

/** Авторы в формате карточки: «Имя%MB$id%MB$». */
fun List<ArtistCreditObject>?.toArtistRefs(): List<String> =
    this?.map { credit ->
        val name = pickReadableName(
            name = credit.name ?: credit.artist.name.orEmpty(),
            aliases = credit.artist.aliases.toNameVariants(),
            sortName = credit.artist.sortName
        )
        formatArtistRef(name, credit.artist.id)
    }.orEmpty()

// ───────────────────────────── издания и обложки ─────────────────────────────

/** Самое раннее официальное издание; без официальных берётся самое раннее из остальных. */
fun List<Release>.earliestOfficial(): Release? =
    filter { it.status.equals(OFFICIAL, ignoreCase = true) }.ifEmpty { this }
        .minByOrNull { it.date?.takeIf { date -> date.isNotBlank() } ?: "9999" }

/** У записи своей обложки нет: берётся обложка альбома, в котором она вышла раньше всего. */
private fun Recording.cover(): ImageData {
    val release = releases?.earliestOfficial() ?: return ImageData.Url("")
    return ImageData.Url(
        release.releaseGroup?.coverArtUrl(CoverArtSize.MEDIUM_500) ?: release.coverArtUrl(CoverArtSize.MEDIUM_500)
    )
}

fun albumCoverUrl(releaseGroupMbid: String): String =
    ReleaseGroup(id = releaseGroupMbid).coverArtUrl(CoverArtSize.MEDIUM_500)

private fun String?.year(): Int? = this?.take(4)?.toIntOrNull()

// ───────────────────────────── ссылки ─────────────────────────────

/** Действующая ссылка на YouTube из url-rels. */
fun List<MbRelation>?.youTubeUrl(): String? =
    this?.filter { it.ended != true }
        ?.firstNotNullOfOrNull { relation -> relation.url?.resource?.youTubeVideoId() }
        ?.let { youTubeUrl(it) }

/** MBID записи-клипа, если у трека он есть. */
fun List<MbRelation>?.musicVideoRecordingId(): String? =
    this?.firstOrNull { it.type.equals(MUSIC_VIDEO, ignoreCase = true) && it.recording != null }?.recording?.id

/** Канал артиста на YouTube. Обычный лучше канала YouTube Music: аватарку на нём ставит сам артист. */
fun List<MbRelation>?.youTubeChannel(): String? =
    this?.filter { it.ended != true }
        ?.sortedBy { !it.type.equals(YOUTUBE, ignoreCase = true) }
        ?.firstNotNullOfOrNull { it.url?.resource?.youTubeChannelUrl() }

// ───────────────────────────── жанры ─────────────────────────────

private val tagToMusicGenre: Map<String, MusicGenre> = mapOf(
    "rock" to MusicGenre.Rock,
    "j-rock" to MusicGenre.Rock,
    "alternative rock" to MusicGenre.Rock,
    "jazz" to MusicGenre.Jazz,
    "lo-fi" to MusicGenre.LoFi,
    "lo-fi hip hop" to MusicGenre.LoFi,
    "pop" to MusicGenre.Pop,
    "j-pop" to MusicGenre.Pop,
    "k-pop" to MusicGenre.Pop,
    "classical" to MusicGenre.Classical,
    "metal" to MusicGenre.Metal,
    "heavy metal" to MusicGenre.Metal,
    "electronic" to MusicGenre.Electronic,
    "electropop" to MusicGenre.Electronic,
    "hip hop" to MusicGenre.HipHop,
    "country" to MusicGenre.Country,
    "ambient" to MusicGenre.Ambient,
)

fun Recording.musicGenres(): List<GridGenreItem> =
    (genres.orEmpty().map { it.name } + tags.orEmpty().map { it.name })
        .mapNotNull { tagToMusicGenre[it.lowercase()] }
        .distinct()

/** Тег MusicBrainz для LB Radio. */
val MusicGenre.musicBrainzTag: String
    get() = when (this) {
        MusicGenre.Rock -> "rock"
        MusicGenre.Jazz -> "jazz"
        MusicGenre.LoFi -> "lo-fi"
        MusicGenre.Pop -> "pop"
        MusicGenre.Classical -> "classical"
        MusicGenre.Metal -> "metal"
        MusicGenre.Electronic -> "electronic"
        MusicGenre.HipHop -> "hip hop"
        MusicGenre.Country -> "country"
        MusicGenre.Ambient -> "ambient"
    }

// ───────────────────────────── карточки ─────────────────────────────

private fun ObjectData.Card.toWebEntity(position: Int): ObjectEntity = ObjectEntity(
    id = externalId?.uuidToLongId() ?: -1L,
    parentId = null,
    source = EntitySourceType.Web,
    page = PageType.Music,
    position = position,
    elementType = getElementType(),
    link = LinkData.Self,
    isUserCreated = false,
    name = name,
    externalId = externalId,
    info = this
)

/** Веб-карточка с готовым id "Web_...": одинаковым для одной и той же сущности. */
@Suppress("UNCHECKED_CAST")
private fun <T : ObjectData.Card> T.asWebCard(position: Int = 0): T =
    toWebEntity(position).let { it.info.injectLocalObjectEntityData(it) as T }

/**
 * @param linksLoaded запись пришла вместе с url-rels: отсутствие ссылки значит, что её нет в MusicBrainz.
 * Если у трека есть запись-клип, ссылка может быть у неё, и это ещё предстоит узнать
 */
fun Recording.toMusicCard(position: Int = 0, linksLoaded: Boolean = false): ObjectData.Card.Music =
    ObjectData.Card.Music(
        name = title.orEmpty(),
        authors = artistCredit.toArtistRefs(),
        image = cover(),
        genre = musicGenres(),
        externalId = id,
        durationMs = length,
        song = relations.youTubeUrl()?.let { LinkData.Url(it) },
        isLinkChecked = linksLoaded && (relations.youTubeUrl() != null || relations.musicVideoRecordingId() == null)
    ).asWebCard(position)

fun Recording.toObjectEntity(position: Int): ObjectEntity = toMusicCard(position).toWebEntity(position)

fun ReleaseGroup.toAlbumCard(position: Int = 0): ObjectData.Card.Album {
    val refs = artistCredit.toArtistRefs()
    return ObjectData.Card.Album(
        name = title.orEmpty(),
        author = refs.firstOrNull().orEmpty(),
        authors = refs,
        image = ImageData.Url(coverArtUrl(CoverArtSize.MEDIUM_500)),
        isSingle = primaryType.equals(SINGLE, ignoreCase = true),
        externalId = id,
        albumType = primaryType,
        year = firstReleaseDate.year()
    ).asWebCard(position)
}

fun ReleaseGroup.toObjectEntity(position: Int): ObjectEntity = toAlbumCard(position).toWebEntity(position)

fun Artist.toArtistCard(position: Int = 0, image: ImageData = ImageData.Url("")): ObjectData.Card.Artist =
    ObjectData.Card.Artist(
        name = readableName,
        image = image,
        artistType = ArtistType.Music,
        externalId = id
    ).asWebCard(position)

fun Artist.toObjectEntity(position: Int): ObjectEntity = toArtistCard(position).toWebEntity(position)

fun webArtistCard(mbid: String?, name: String, position: Int = 0): ObjectData.Card.Artist =
    ObjectData.Card.Artist(
        name = name,
        image = ImageData.Url(""),
        artistType = ArtistType.Music,
        externalId = mbid
    ).asWebCard(position)

/**
 * Запись из статистики ListenBrainz.
 *
 * @param artists исполнители по отдельности, если их несколько: в самой статистике они слиты в одну строку
 */
fun TopRecording.toMusicCard(position: Int = 0, artists: List<ArtistRef>? = null): ObjectData.Card.Music = ObjectData.Card.Music(
    name = recordingName.orEmpty(),
    authors = artists?.map { it.format() }
        ?: listOf(formatArtistRef(artistName.orEmpty(), artistMbids.singleOrNull())),
    image = ImageData.Url(coverArtUrl(caaReleaseMbid, caaId).orEmpty()),
    externalId = recordingMbid,
    durationMs = length
).asWebCard(position)

private fun RecordingMetadata.cover(): ImageData = ImageData.Url(
    coverArtUrl(release?.caaReleaseMbid, release?.caaId)
        ?: release?.releaseGroupMbid?.let { albumCoverUrl(it) }.orEmpty()
)

private fun RecordingMetadata.artistRefs(): List<String> =
    artist?.artists.orEmpty()
        .mapNotNull { item -> item.name?.takeIf { it.isNotBlank() }?.let { formatArtistRef(it, item.artistMbid) } }
        .ifEmpty { listOf(formatArtistRef(artist?.name.orEmpty(), null)) }

/** null, если ListenBrainz не знает названия */
fun RecordingMetadata.toMusicCard(recordingMbid: String): ObjectData.Card.Music? {
    return ObjectData.Card.Music(
        name = recording?.name?.takeIf { it.isNotBlank() } ?: return null,
        authors = artistRefs(),
        image = cover(),
        externalId = recordingMbid,
        durationMs = recording?.length
    ).asWebCard()
}

/** Альбом, в котором вышла запись, или null, если он неизвестен */
fun RecordingMetadata.toAlbumCard(): ObjectData.Card.Album? {
    // у трека могут быть приглашённые исполнители, а альбом принадлежит первому
    val author = artistRefs().first()
    return ObjectData.Card.Album(
        name = release?.name?.takeIf { it.isNotBlank() } ?: return null,
        author = author,
        authors = listOf(author),
        image = cover(),
        externalId = release?.releaseGroupMbid?.takeIf { it.isNotBlank() } ?: return null
    ).asWebCard()
}

fun TopReleaseGroup.toAlbumCard(position: Int = 0): ObjectData.Card.Album {
    val artists = artist?.artists.orEmpty()
    // «A & B» это два исполнителя, и у каждого своя страница
    val refs = artists.mapNotNull { item ->
        item.creditName?.takeIf { it.isNotBlank() }?.let { formatArtistRef(it, item.artistMbid) }
    }.ifEmpty { listOf(formatArtistRef(artist?.name.orEmpty(), artists.singleOrNull()?.artistMbid)) }
    return ObjectData.Card.Album(
        name = releaseGroup?.name.orEmpty(),
        author = refs.first(),
        authors = refs,
        image = ImageData.Url(albumCoverUrl(releaseGroupMbid)),
        isSingle = releaseGroup?.type.equals(SINGLE, ignoreCase = true),
        externalId = releaseGroupMbid,
        albumType = releaseGroup?.type,
        year = releaseGroup?.date.year()
    ).asWebCard(position)
}

/** Альбомы отдельно, синглы и EP отдельно. */
val ObjectData.Card.Album.isSingleOrEp: Boolean
    get() = isSingle || albumType.equals(SINGLE, ignoreCase = true) || albumType.equals("EP", ignoreCase = true)
