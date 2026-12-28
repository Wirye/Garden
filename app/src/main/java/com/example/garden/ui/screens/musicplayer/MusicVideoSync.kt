package com.example.garden.ui.screens.musicplayer

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val SYNC_INTERVAL_MS = 200L
private const val DRIFT_THRESHOLD_MS = 350L

/** Беззвучное видео, ведомое аудио: videoPos = audioPos % videoDuration. */
class MusicVideoSync(
    context: Context,
    private val audio: Player,
    videoUri: Uri,
    mediaSourceFactory: MediaSource.Factory,
) {
    val player: ExoPlayer = ExoPlayer.Builder(context).setMediaSourceFactory(mediaSourceFactory).build().apply {
        // без аудиодорожки: нет декодера, нет конфликтов с аудиофокусом
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            .build()
        volume = 0f
        repeatMode = Player.REPEAT_MODE_ONE // короткое видео крутится само, sync лишь подправляет
        setMediaItem(MediaItem.fromUri(videoUri))
        prepare()
    }

    private var job: Job? = null

    fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                syncOnce()
                delay(SYNC_INTERVAL_MS)
            }
        }
    }

    fun release() {
        job?.cancel()
        job = null
        player.release()
    }

    private fun syncOnce() {
        val videoDuration = player.duration
        if (videoDuration == C.TIME_UNSET || videoDuration <= 0L) return // ещё не подготовлено

        val target = audio.currentPosition.coerceAtLeast(0L) % videoDuration
        if (circularDistance(player.currentPosition, target, videoDuration) > DRIFT_THRESHOLD_MS) {
            player.seekTo(target)
        }

        // isPlaying == false при паузе, буферизации и после конца трека: видео стоит на нужном кадре
        val shouldPlay = audio.isPlaying
        if (player.playWhenReady != shouldPlay) player.playWhenReady = shouldPlay
    }
}

/** Расстояние на «окружности» длиной period: на стыке петли 0 и period-10 мс это 10 мс, а не вся длина. */
private fun circularDistance(a: Long, b: Long, period: Long): Long {
    val d = abs(a - b) % period
    return minOf(d, period - d)
}
