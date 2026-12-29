package com.example.garden.utils

import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.TrackLinkEntity

/**
 * Веб-трек вместе со ссылкой из таблицы track_links. Ссылка пользователя важнее той, что пришла из MusicBrainz.
 * У локальной карточки ссылка своя, поэтому она не меняется.
 */
fun ObjectData.Card.Music.withLink(link: TrackLinkEntity?): ObjectData.Card.Music = when {
    link == null || !id.isWebId() -> this
    link.url == null -> if (isPlayable) this else copy(isLinkChecked = true)
    link.isManual || !isPlayable -> copy(song = LinkData.Url(link.url), isLinkChecked = true)
    else -> this
}

@Suppress("UNCHECKED_CAST")
fun <T : ObjectData.Card> T.withKnownLink(links: Map<String, TrackLinkEntity>): T =
    if (this is ObjectData.Card.Music) withLink(links[externalId]) as T else this

/** Ссылку ещё не искали: есть она или нет, неизвестно */
val ObjectData.Card.Music.isLinkUnknown: Boolean
    get() = !isPlayable && !isLinkChecked && externalId != null
