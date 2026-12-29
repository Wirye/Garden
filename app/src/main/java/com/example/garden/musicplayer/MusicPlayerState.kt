package com.example.garden.musicplayer

import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.ObjectData

enum class MusicDisplayMode { Audio, Video }

data class MusicPlayerState(
    val track: ObjectData.Card.Music? = null,
    /** Кадр из видео, если у трека нет своей обложки. В карточку не записывается */
    val videoFrame: ImageData? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val repeatOne: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val hasError: Boolean = false,
    val displayMode: MusicDisplayMode = MusicDisplayMode.Audio,
    /** По ссылке трека действительно есть видео: у YouTube это становится известно не сразу */
    val hasVideo: Boolean = false,
) {
    /** Что показывать вместо обложки */
    val cover: ImageData? get() = videoFrame ?: track?.image
    val hasLyrics: Boolean get() = !track?.lyrics.isNullOrBlank()
}
