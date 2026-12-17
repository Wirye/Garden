package com.example.garden.musicplayer

import com.example.garden.database.entities.ObjectData

enum class MusicDisplayMode { Audio, Video }

data class MusicPlayerState(
    val track: ObjectData.Card.Music? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val repeatOne: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val hasError: Boolean = false,
    val displayMode: MusicDisplayMode = MusicDisplayMode.Audio,
) {
    val hasVideo: Boolean get() = track?.horizontalVideo != null
    val hasLyrics: Boolean get() = !track?.lyrics.isNullOrBlank()
}

/** Как по id трека (mediaId = card.id) получить карточку, если её нет в кэше контроллера. Подключим вместе с очередью. */
fun interface MusicTrackResolver {
    suspend fun resolve(mediaId: String): ObjectData.Card.Music?
}
