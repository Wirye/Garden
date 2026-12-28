package com.example.garden.ui.utils

import com.example.garden.R
import com.example.garden.database.entities.ObjectData

/** Название типа альбома: «Альбом», «Сингл» или EP. Остальные типы MusicBrainz показываются как альбом. */
val ObjectData.Card.Album.albumTypeNameId: Int
    get() = when {
        albumType.equals("EP", ignoreCase = true) -> R.string.albumTypeEp
        isSingle || albumType.equals("Single", ignoreCase = true) -> R.string.albumTypeSingle
        else -> R.string.albumTypeAlbum
    }
