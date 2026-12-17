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

/** Имена авторов трека для показа (без служебных %MB$..%MB$). */
fun ObjectData.Card.Music.artistNames(): List<String> =
    authors.map { parseArtistRef(it).name }
        .ifEmpty { listOf(parseArtistRef(author).name) }
        .filter { it.isNotBlank() }
