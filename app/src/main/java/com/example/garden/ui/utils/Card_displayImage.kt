package com.example.garden.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.withCoverFallback

/** Аватарки, найденные в Deezer. Общие для всех экранов: одного артиста ищем один раз. */
@Stable
class ArtistAvatars(private val find: suspend (name: String) -> ImageData?) {
    private val images = mutableStateMapOf<String, ImageData>()

    operator fun get(name: String): ImageData? = images[name.normalizeForMatch()]

    suspend fun load(name: String) {
        if (get(name) == null) find(name)?.let { images[name.normalizeForMatch()] = it }
    }
}

val LocalArtistAvatars = compositionLocalOf { ArtistAvatars { null } }

/**
 * Картинка, с которой карточку показывать: своя, а если её нет, то для альбома с MBID обложка из Cover Art Archive,
 * для артиста аватарка из Deezer. В карточку она не записывается.
 */
@Composable
fun ObjectData.Card.displayImage(): ImageData {
    val image = withCoverFallback().image
    if (this !is ObjectData.Card.Artist || artistType != ArtistType.Music || !image.isNull()) return image

    val avatars = LocalArtistAvatars.current
    LaunchedEffect(avatars, name) { avatars.load(name) }
    return avatars[name] ?: image
}
