package com.example.garden.utils

import com.example.garden.database.entities.ObjectData

/** id, который пользователь указал сам в редакторе: он главнее автоматической связи. */
val ObjectData.Card.manualExternalId: String?
    get() = when (this) {
        is ObjectData.Card.Anime -> anilibriaCardId?.toString()
        is ObjectData.Card.Manga -> mangadexCardId
        is ObjectData.Card.Music -> musicBrainzCardId
        is ObjectData.Card.Album -> musicBrainzCardId
        is ObjectData.Card.Artist -> musicBrainzCardId
        is ObjectData.Card.Playlist -> null
    }?.takeIf { it.isNotBlank() }

/** Связь поставила программа, значит, её можно разорвать кнопкой «Это не тот». */
val ObjectData.Card.isAutoLinked: Boolean
    get() = id.isLocalId() && externalId != null && manualExternalId == null
