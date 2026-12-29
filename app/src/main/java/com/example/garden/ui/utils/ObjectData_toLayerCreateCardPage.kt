package com.example.garden.ui.utils

import com.example.garden.Layer
import com.example.garden.database.entities.CarouselType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.PlayListType

fun ObjectData.Card.toLayerCreateCardPage(parentId: Long, carouselType: CarouselType) : Layer.CreateCardPage {
    return Layer.CreateCardPage(
        name = this.name,
        carouselType = carouselType,
        parentId = parentId,
        cardId = this.id,
        cardPosition = this.position,
        description = when(this) {
            is ObjectData.Card.Anime -> this.description
            is ObjectData.Card.Manga -> this.description
            is ObjectData.Card.Music -> ""
            is ObjectData.Card.Playlist -> ""
            is ObjectData.Card.Artist -> ""
            is ObjectData.Card.Album -> ""
        },
        authorsList = when (this) {
            is ObjectData.Card.Music -> authors
            is ObjectData.Card.Album -> authors.ifEmpty { listOf(author) }
            else -> listOf(this.author)
        },
        image = this.image,
        cardType = when(this) {
            is ObjectData.Card.Anime -> ElementType.AnimeCard
            is ObjectData.Card.Manga -> ElementType.MangaCard
            is ObjectData.Card.Music -> ElementType.MusicCard
            is ObjectData.Card.Playlist -> ElementType.PlaylistCard
            is ObjectData.Card.Album -> ElementType.AlbumCard
            is ObjectData.Card.Artist -> ElementType.ArtistCard
        },
        artistType = (this as? ObjectData.Card.Artist)?.artistType,
        genreList = this.genre,
        episodesList = if (this is ObjectData.Card.Anime) episodesList else emptyList(),
        chaptersList = if (this is ObjectData.Card.Manga) chaptersList else emptyList(),
        cardsList = when (this) {
            is ObjectData.Card.Playlist -> cardsList
            is ObjectData.Card.Album -> songs
            else -> emptyList()
        },
        song = if (this is ObjectData.Card.Music) song else null,
        sourceLink = if (this is ObjectData.Card.Music) sourceLink else null,
        horizontalVideo = if (this is ObjectData.Card.Music) horizontalVideo else null,
        playlistType = if (this is ObjectData.Card.Playlist) playListType else PlayListType.Music,
        anilibriaCardId = if (this is ObjectData.Card.Anime) anilibriaCardId else null,
        mangadexCardId = if (this is ObjectData.Card.Manga) mangadexCardId else null,
        musicBrainzCardId = when(this) {
            is ObjectData.Card.Music -> musicBrainzCardId
            is ObjectData.Card.Album -> musicBrainzCardId
            is ObjectData.Card.Artist -> musicBrainzCardId
            else -> null
        },
        lyrics = if (this is ObjectData.Card.Music) lyrics else null
    )
}
