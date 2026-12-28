package com.example.garden.utils

import android.content.Context
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData

/** Дописать треку длительность его файла: по ней трек сопоставляется с MusicBrainz и LRCLIB. */
suspend fun ObjectData.withMediaDuration(context: Context): ObjectData {
    if (this !is ObjectData.Card.Music) return this
    val path = (song as? LinkData.Device)?.path?.takeIf { it.isNotBlank() } ?: return this
    val duration = context.getMediaDuration(path)
    return if (duration > 0) copy(durationMs = duration) else this
}
