package com.example.garden.musicplayer

import com.example.garden.database.entities.ObjectData
import com.example.garden.utils.videoLink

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
    val hasVideo: Boolean get() = track?.videoLink() != null
    val hasLyrics: Boolean get() = !track?.lyrics.isNullOrBlank()
}
