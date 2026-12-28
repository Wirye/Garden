package com.example.garden.utils

import com.example.garden.database.entities.ObjectData

/** Карточка без «Редактировать» и «Удалить»: этими действиями управляет isUserCreated. */
fun ObjectData.asReadOnly(): ObjectData = when (this) {
    is ObjectData.Carousel -> copy(isUserCreated = false)
    is ObjectData.Card.Anime -> copy(isUserCreated = false)
    is ObjectData.Card.Manga -> copy(isUserCreated = false)
    is ObjectData.Card.Music -> copy(isUserCreated = false)
    is ObjectData.Card.Album -> copy(isUserCreated = false)
    is ObjectData.Card.Artist -> copy(isUserCreated = false)
    is ObjectData.Card.Playlist -> copy(isUserCreated = false)
}
