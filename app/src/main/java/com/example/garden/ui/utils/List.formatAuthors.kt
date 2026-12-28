package com.example.garden.ui.utils

import com.example.garden.musicplayer.parseArtistRef

/** Имена через запятую. Служебный id MusicBrainz не показывается. */
fun List<String>.formatAuthors(): String {
    val names = map { parseArtistRef(it).name }.filter { it.isNotBlank() }
    return when (names.size) {
        0 -> ""
        1 -> names.first()
        else -> names.dropLast(1).joinToString(", ") + " & " + names.last()
    }
}
