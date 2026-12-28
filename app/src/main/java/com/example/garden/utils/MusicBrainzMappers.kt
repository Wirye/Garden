package com.example.garden.utils

import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.PageType
import com.github.wirye.musicBrainzkt.model.Artist
import com.github.wirye.musicBrainzkt.model.Recording
import com.github.wirye.musicBrainzkt.model.ReleaseGroup
import java.util.UUID

fun String.musicBrainzLongId(): Long =
    runCatching { UUID.fromString(this).mostSignificantBits and Long.MAX_VALUE }
        .getOrElse { hashCode().toLong() and Long.MAX_VALUE }

fun Recording.toObjectEntity(position: Int, sourceType: EntitySourceType = EntitySourceType.Web): ObjectEntity {
    val longId = id.musicBrainzLongId()
    val artistName = artistCredit?.joinToString("") { (it.name ?: it.artist.name.orEmpty()) + (it.joinphrase ?: "") } ?: ""
    val card = ObjectData.Card.Music(
        id = "${sourceType.name}_$longId",
        position = position,
        link = LinkData.Self,
        isUserCreated = false,
        name = title.orEmpty(),
        author = artistName,
        image = ImageData.Url("https://www.google.com/s2/favicons?domain=musicbrainz.org&sz=128"),
        authors = artistCredit?.mapNotNull { it.name ?: it.artist.name } ?: emptyList(),
        musicBrainzCardId = id
    )
    return ObjectEntity(
        id = longId,
        parentId = null,
        source = sourceType,
        page = PageType.Home,
        position = position,
        elementType = ElementType.MusicCard,
        link = LinkData.Self,
        isUserCreated = false,
        name = title.orEmpty(),
        info = card
    )
}

fun Artist.toObjectEntity(position: Int, sourceType: EntitySourceType = EntitySourceType.Web): ObjectEntity {
    val longId = id.musicBrainzLongId()
    val card = ObjectData.Card.Artist(
        id = "${sourceType.name}_$longId",
        position = position,
        link = LinkData.Self,
        isUserCreated = false,
        name = name.orEmpty(),
        author = disambiguation.orEmpty(),
        image = ImageData.Url("https://www.google.com/s2/favicons?domain=musicbrainz.org&sz=128"),
        artistType = ArtistType.Music,
        musicBrainzCardId = id
    )
    return ObjectEntity(
        id = longId,
        parentId = null,
        source = sourceType,
        page = PageType.Home,
        position = position,
        elementType = ElementType.ArtistCard,
        link = LinkData.Self,
        isUserCreated = false,
        name = name.orEmpty(),
        info = card
    )
}

fun ReleaseGroup.toObjectEntity(position: Int, sourceType: EntitySourceType = EntitySourceType.Web): ObjectEntity {
    val longId = id.musicBrainzLongId()
    val artistName = artistCredit?.joinToString("") { (it.name ?: it.artist.name.orEmpty()) + (it.joinphrase ?: "") } ?: ""
    val card = ObjectData.Card.Album(
        id = "${sourceType.name}_$longId",
        position = position,
        link = LinkData.Self,
        isUserCreated = false,
        name = title.orEmpty(),
        author = artistName,
        image = ImageData.Url("https://coverartarchive.org/release-group/$id/front-250"),
        isSingle = primaryType?.equals("Single", ignoreCase = true) == true,
        musicBrainzCardId = id,
        authors = artistCredit?.mapNotNull { it.name ?: it.artist.name } ?: emptyList()
    )
    return ObjectEntity(
        id = longId,
        parentId = null,
        source = sourceType,
        page = PageType.Home,
        position = position,
        elementType = ElementType.AlbumCard,
        link = LinkData.Self,
        isUserCreated = false,
        name = title.orEmpty(),
        info = card
    )
}
