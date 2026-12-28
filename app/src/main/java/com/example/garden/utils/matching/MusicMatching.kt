package com.example.garden.utils.matching

import com.github.wirye.musicBrainzkt.model.Artist
import com.github.wirye.musicBrainzkt.model.ArtistCreditObject
import com.github.wirye.musicBrainzkt.model.Recording
import com.github.wirye.musicBrainzkt.model.ReleaseGroup
import kotlin.math.abs

const val TRACK_DURATION_TOLERANCE_MS = 3_000L

/** То, что известно о локальном треке и нужно для сравнения с MusicBrainz. */
data class LocalTrack(
    val name: String,
    val artists: List<String>,
    /** null или 0, если неизвестна */
    val durationMs: Long? = null,
    /** Названия локальных альбомов, в которых лежит трек */
    val albums: List<String> = emptyList()
)

sealed interface TrackMatch {
    /** Можно записать в externalId */
    data class Exact(val recording: Recording) : TrackMatch

    /** Проверить длительность нечем: годится только для показа */
    data class Inexact(val recording: Recording) : TrackMatch

    data object None : TrackMatch
}

val TrackMatch.recordingOrNull: Recording?
    get() = when (this) {
        is TrackMatch.Exact -> recording
        is TrackMatch.Inexact -> recording
        TrackMatch.None -> null
    }

fun Artist.allNames(): List<String> =
    listOfNotNull(name, sortName) + aliases.orEmpty().flatMap { listOfNotNull(it.name, it.sortName) }

fun ArtistCreditObject.allNames(): List<String> = listOfNotNull(name) + artist.allNames()

fun durationsMatch(a: Long?, b: Long?): Boolean =
    a != null && b != null && a > 0 && b > 0 && abs(a - b) <= TRACK_DURATION_TOLERANCE_MS

fun Recording.titleMatches(name: String): Boolean =
    name.matchesAny(listOf(title) + aliases.orEmpty().map { it.name })

/** Хотя бы один локальный автор есть среди исполнителей. */
fun List<ArtistCreditObject>?.matchesArtists(artists: List<String>): Boolean {
    val variants = this?.flatMap { it.allNames() }.orEmpty()
    return artists.any { it.matchesAny(variants) }
}

/**
 * Название и исполнитель обязаны совпасть, дальше решает длительность (±3 с).
 * Если её нет с одной из сторон, решает общий альбом, а без альбома единственный кандидат считается неточным.
 */
fun matchTrack(
    local: LocalTrack,
    candidates: List<Recording>,
    dontMatch: Collection<String> = emptyList()
): TrackMatch {
    val same = candidates.filter {
        it.id !in dontMatch && it.titleMatches(local.name) && it.artistCredit.matchesArtists(local.artists)
    }
    val localDuration = local.durationMs?.takeIf { it > 0 }

    if (localDuration != null) {
        same.filter { durationsMatch(it.length, localDuration) }
            .minByOrNull { abs((it.length ?: 0L) - localDuration) }
            ?.let { return TrackMatch.Exact(it) }
    }

    // Длительности известны и разошлись: это другая запись
    val undecided = if (localDuration == null) same else same.filter { (it.length ?: 0L) <= 0L }

    undecided.firstOrNull { recording ->
        val releaseNames = recording.releases.orEmpty().flatMap { listOf(it.title, it.releaseGroup?.title) }
        local.albums.any { it.matchesAny(releaseNames) }
    }?.let { return TrackMatch.Exact(it) }

    return undecided.singleOrNull()?.let { TrackMatch.Inexact(it) } ?: TrackMatch.None
}

/** Альбом: название, исполнитель и хотя бы один общий трек. */
fun matchAlbum(
    name: String,
    artists: List<String>,
    localTracks: List<LocalTrack>,
    candidate: ReleaseGroup,
    candidateTracks: List<String>,
    dontMatch: Collection<String> = emptyList()
): Boolean =
    candidate.id !in dontMatch &&
            name.matchesAny(listOf(candidate.title) + candidate.aliases.orEmpty().map { it.name }) &&
            candidate.artistCredit.matchesArtists(artists) &&
            localTracks.any { it.name.matchesAny(candidateTracks) }

/**
 * Артист: имя и один трек с совпавшей длительностью либо два трека по названию.
 *
 * @param recordings записи, про которые уже известно, что их исполняет [artist]
 */
fun matchArtist(
    name: String,
    localTracks: List<LocalTrack>,
    artist: Artist,
    recordings: List<Recording>,
    dontMatch: Collection<String> = emptyList()
): Boolean {
    if (artist.id in dontMatch || !name.matchesAny(artist.allNames())) return false
    val byName = localTracks.distinctBy { it.name.normalizeForMatch() }
        .associateWith { track -> recordings.filter { it.titleMatches(track.name) } }
        .filterValues { it.isNotEmpty() }
    return byName.size >= 2 ||
            byName.any { (track, found) -> found.any { durationsMatch(it.length, track.durationMs) } }
}
