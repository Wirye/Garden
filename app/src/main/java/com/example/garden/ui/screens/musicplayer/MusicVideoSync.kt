package com.example.garden.ui.screens.musicplayer

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val SYNC_INTERVAL_MS = 200L

/** Сколько видео должно быть загружено, чтобы его показать: звук уже играет, и ждать большой запас незачем */
private const val BUFFER_TO_START_MS = 300
private const val BUFFER_TO_RESUME_MS = 1_000

/** Сколько раз открывать видео заново после ошибки */
private const val MAX_RESTARTS = 2

/**
 * Беззвучное видео, ведомое аудио: videoPos = audioPos % videoDuration.
 *
 * @param onError ошибка загрузки: ссылку на поток стоит получить заново
 * @param onFailed открыть видео не вышло и после повторов
 */
@OptIn(UnstableApi::class)
class MusicVideoSync(
    context: Context,
    private val audio: Player,
    videoUri: Uri,
    mediaSourceFactory: MediaSource.Factory,
    private val onError: () -> Unit,
    private val onFailed: () -> Unit
) {
    private val follower = VideoFollower()
    private var restarts = 0

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_READY) return
            follower.onReady(SystemClock.elapsedRealtime())
            syncOnce()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e("MusicVideoSync", "Видео не открылось: ${error.errorCodeName}", error)
            onError()
            if (restarts++ < MAX_RESTARTS) load() else onFailed()
        }
    }

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                    DefaultLoadControl.DEFAULT_MAX_BUFFER_MS,
                    BUFFER_TO_START_MS,
                    BUFFER_TO_RESUME_MS
                )
                .build()
        )
        .build()
        .apply {
            // без аудиодорожки: нет декодера, нет конфликтов с аудиофокусом
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE // короткое видео крутится само, sync лишь подправляет
        }

    private val mediaItem = MediaItem.fromUri(videoUri)
    private var job: Job? = null

    init {
        player.addListener(listener)
        load()
    }

    /** Сразу с нужного места: иначе сначала загрузилось бы начало */
    private fun load() {
        follower.onLoadStarted(SystemClock.elapsedRealtime())
        player.setMediaItem(mediaItem, follower.startPosition(audio.currentPosition, audio.isPlaying))
        player.prepare()
    }

    fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                syncOnce()
                delay(SYNC_INTERVAL_MS.milliseconds)
            }
        }
    }

    fun release() {
        job?.cancel()
        job = null
        player.removeListener(listener)
        player.release()
    }

    private fun syncOnce() {
        val duration = player.duration
        if (duration == C.TIME_UNSET || duration <= 0L || player.playbackState == Player.STATE_IDLE) return

        val step = follower.next(
            nowMs = SystemClock.elapsedRealtime(),
            audioMs = audio.currentPosition.coerceAtLeast(0L),
            // false при паузе, буферизации и после конца трека: видео стоит на нужном кадре
            isAudioPlaying = audio.isPlaying,
            videoMs = player.currentPosition,
            durationMs = duration,
            isVideoLoading = player.playbackState == Player.STATE_BUFFERING
        )
        when (step) {
            is VideoStep.Seek -> player.seekTo(step.positionMs)
            is VideoStep.Play -> {
                if (player.playbackParameters.speed != step.speed) player.setPlaybackSpeed(step.speed)
                player.playWhenReady = true
            }

            VideoStep.Hold -> player.playWhenReady = false
        }
    }
}
