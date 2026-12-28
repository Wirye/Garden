package com.example.garden.musicplayer

import com.example.garden.database.entities.ObjectData

data class ArtistRef(val name: String, val musicBrainzId: String?)

private const val MB_MARKER = "%MB$"

/** "YOASOBI%MB$id%MB$" -> ArtistRef("YOASOBI", "id"); обычный ник -> ArtistRef(ник, null). */
fun parseArtistRef(raw: String): ArtistRef {
    val start = raw.indexOf(MB_MARKER)
    if (start < 0) return ArtistRef(raw.trim(), null)
    val idStart = start + MB_MARKER.length
    val end = raw.indexOf(MB_MARKER, idStart)
    val id = if (end > idStart) raw.substring(idStart, end) else null
    return ArtistRef(raw.substring(0, start).trim(), id)
}

/** Обратное к [parseArtistRef]: без id остаётся просто имя. */
fun formatArtistRef(name: String, musicBrainzId: String?): String =
    if (musicBrainzId.isNullOrBlank()) name.trim() else "${name.trim()}$MB_MARKER$musicBrainzId$MB_MARKER"

fun ArtistRef.format(): String = formatArtistRef(name, musicBrainzId)

/** Авторы карточки вместе с их MBID. У треков и альбомов их может быть несколько. */
fun ObjectData.Card.artistRefs(): List<ArtistRef> {
    val raw = when (this) {
        is ObjectData.Card.Music -> authors.ifEmpty { listOf(author) }
        is ObjectData.Card.Album -> authors.ifEmpty { listOf(author) }
        else -> listOf(author)
    }
    return raw.map { parseArtistRef(it) }.filter { it.name.isNotBlank() }
}

/** Имена авторов для показа (без служебных %MB$..%MB$). */
fun ObjectData.Card.artistNames(): List<String> = artistRefs().map { it.name }
