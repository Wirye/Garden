package com.example.garden.utils

import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData

/** Есть ли у карточки то, чего ещё нет на устройстве. Точно это известно только после запроса к источнику. */
val ObjectData.Card.canBeDownloaded: Boolean
    get() = when (this) {
        is ObjectData.Card.Anime -> anilibriaCardId != null || externalId != null
        is ObjectData.Card.Manga -> mangadexCardId != null || externalId != null
        is ObjectData.Card.Music -> audioLink() !is LinkData.Device
        is ObjectData.Card.Album -> externalId != null || songs.isNotEmpty()
        is ObjectData.Card.Artist, is ObjectData.Card.Playlist -> false
    }
