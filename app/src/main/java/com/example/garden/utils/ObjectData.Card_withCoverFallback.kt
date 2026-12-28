package com.example.garden.utils

import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.ui.utils.isNull

/** Альбом без баннера, но с MBID показывается с обложкой из Cover Art Archive. Запросов не требует. */
@Suppress("UNCHECKED_CAST")
fun <T : ObjectData.Card> T.withCoverFallback(): T {
    val mbid = externalId ?: return this
    return if (this is ObjectData.Card.Album && image.isNull()) {
        copy(image = ImageData.Url(albumCoverUrl(mbid))) as T
    } else this
}
