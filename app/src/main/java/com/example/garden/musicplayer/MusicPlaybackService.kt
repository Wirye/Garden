package com.example.garden.musicplayer

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.garden.App
import com.example.garden.R
import com.example.garden.database.entities.CollectionType
import com.example.garden.repository.queue.QueueEntry
import com.example.garden.repository.queue.QueueStart
import com.example.garden.repository.stream.StreamException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Сколько треков подряд можно пропустить из-за ошибок, прежде чем остановиться */
private const val MAX_SKIPPED_IN_ROW = 3

/** Как часто запоминать позицию, в секундах */
private const val SAVE_POSITION_EVERY = 5

/**
 * Играет очередь из [App.queueRepository]. Очередь, рекомендации и история живут здесь, а не в UI,
 * поэтому всё продолжает работать с закрытым приложением.
 */
@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    private val app by lazy { application as App }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer

    private var entries: List<QueueEntry> = emptyList()

    private val tracker = ListenTracker(SystemClock::elapsedRealtime)
    private var historyId: Long? = null

    /** Следующий старт трека вызван человеком, а не автопереходом */
    private var launchedByUser = false

    private var retriedId: String? = null
    private var skippedInRow = 0

    /** До трека дошла сама очередь: только такой можно пропустить, если он не открылся */
    private var isReachedByQueue = false

    override fun onCreate() {
        super.onCreate()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMusicMediaSourceFactory(this, app.streamRepository, app.musicCache))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true) // выдернули наушники — пауза
            .setWakeMode(C.WAKE_MODE_NETWORK)  // треки из сети: с выключенным экраном не должен засыпать и Wi-Fi
            .build()
        player.addListener(playerListener)

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelName(R.string.musicNotificationChannel)
                .build()
        )

        session = MediaSession.Builder(this, UserActionsPlayer(player))
            .setSessionActivity(createOpenAppIntent())
            .build()

        scope.launch { app.queueRepository.starts.collect { start(it) } }
        scope.launch { restoreQueue() }
        scope.launch { trackListening() }
    }

    // ───────────────────────────── очередь ─────────────────────────────

    private suspend fun start(command: QueueStart) {
        load(app.queueRepository.getEntries(), command.id, command.positionMs)
        launchedByUser = true
        onTrackStarted()
        player.playWhenReady = command.playWhenReady
    }

    /** После перезапуска приложения очередь на месте, но сама не заиграет */
    private suspend fun restoreQueue() {
        val currentId = app.queueRepository.currentId.value
        val saved = app.queueRepository.getEntries()
        // пока читали БД, могли уже запустить другой трек
        if (currentId != null && player.mediaItemCount == 0) {
            load(saved, currentId, app.queueRepository.getSavedPosition())
        }
        app.queueRepository.entries.collect { syncQueue(it) }
    }

    private fun load(newEntries: List<QueueEntry>, startId: Long, positionMs: Long) {
        entries = newEntries
        val items = newEntries.mapNotNull { it.toMediaItem() }
        val index = items.indexOfFirst { it.mediaId == startId.toString() }
        if (index < 0) return
        flushListened()
        retriedId = null
        skippedInRow = 0
        isReachedByQueue = false
        player.setMediaItems(items, index, positionMs)
        player.prepare()
        prefetchNext()
    }

    /** Очередь изменилась в БД (дописали, переставили): подстроить плейлист, не прерывая текущий трек */
    private fun syncQueue(newEntries: List<QueueEntry>) {
        entries = newEntries
        val items = newEntries.mapNotNull { it.toMediaItem() }
        val oldIds = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        val newIds = items.map { it.mediaId }
        if (oldIds == newIds || oldIds.isEmpty()) return

        if (newIds.size > oldIds.size && newIds.subList(0, oldIds.size) == oldIds) {
            player.addMediaItems(items.drop(oldIds.size))
        } else {
            // строки с текущим треком нет: очередь построена заново, и сейчас придёт команда start
            val index = newIds.indexOf(player.currentMediaItem?.mediaId)
            if (index < 0) return
            replaceAround(items, index)
        }
        prefetchNext()
    }

    private fun replaceAround(items: List<MediaItem>, currentIndex: Int) {
        val current = player.currentMediaItemIndex
        player.removeMediaItems(current + 1, player.mediaItemCount)
        player.removeMediaItems(0, current)
        player.addMediaItems(items.drop(currentIndex + 1))
        player.addMediaItems(0, items.take(currentIndex))
    }

    /** ExoPlayer предзагружает следующий трек сам, но ссылку для него лучше получить раньше: yt-dlp небыстрый */
    private fun prefetchNext() {
        val next = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: return
        val videoId = player.getMediaItemAt(next).localConfiguration?.uri?.streamVideoId() ?: return
        // сохранённому целиком треку ссылка не нужна
        if (app.musicCache.findComplete(StreamKind.Audio, videoId) == null) app.streamRepository.prefetch(videoId)
    }

    // ───────────────────────────── события плеера ─────────────────────────────

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return // это сделал load()
            isReachedByQueue = reason != Player.MEDIA_ITEM_TRANSITION_REASON_SEEK || skippedInRow > 0
            val id = mediaItem?.mediaId?.toLongOrNull() ?: return
            onTrackStarted()
            app.queueRepository.onCurrentChanged(id)
            prefetchNext()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            tracker.onPlayingChanged(isPlaying)
            if (isPlaying) {
                skippedInRow = 0
            } else {
                flushListened()
                app.queueRepository.savePosition(player.currentPosition)
            }
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)
    }

    private fun handleError(error: PlaybackException) {
        Log.e("MusicPlaybackService", "Ошибка воспроизведения: ${error.errorCodeName}", error)
        val streamError = generateSequence<Throwable>(error) { it.cause }.filterIsInstance<StreamException>().firstOrNull()
        val item = player.currentMediaItem ?: return
        val videoId = item.localConfiguration?.uri?.streamVideoId()

        // Сети нет: остаёмся на треке, повторит кнопка воспроизведения
        val isNetworkError = streamError is StreamException.NoNetwork || streamError == null && (
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)
        if (isNetworkError) {
            app.messages.show(R.string.musicErrorNoNetwork)
            return
        }

        // YouTube просит войти: со следующими треками будет то же самое, поэтому очередь не перебираем
        if (streamError is StreamException.SignInRequired) {
            app.messages.show(R.string.musicErrorSignIn)
            return
        }

        // Ссылка протухла: один раз получаем новую и продолжаем с того же места
        if (videoId != null && streamError == null && retriedId != item.mediaId) {
            retriedId = item.mediaId
            app.streamRepository.invalidate(videoId)
            // испорчен сам файл, а не ссылка на него
            if (error.errorCode in PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED) {
                app.musicCache.remove(videoId)
            }
            player.prepare()
            return
        }

        app.messages.show(
            when {
                streamError is StreamException.VideoGone -> R.string.musicErrorUnavailable
                videoId != null -> R.string.musicErrorStream
                else -> R.string.musicErrorFile
            }
        )
        // трек выбрал человек: вместо него ничего не включаем
        if (isReachedByQueue && player.hasNextMediaItem() && skippedInRow < MAX_SKIPPED_IN_ROW) {
            skippedInRow++
            player.seekToNextMediaItem()
            player.prepare()
        }
    }

    // ───────────────────────────── история ─────────────────────────────

    private fun currentEntry(): QueueEntry? {
        val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return null
        return entries.firstOrNull { it.id == id }
    }

    private fun onTrackStarted() {
        flushListened()
        historyId = null
        val card = currentEntry()?.card ?: return
        // id строки очереди при каждом запуске новый, поэтому «тот же трек» узнаём по карточке
        tracker.onTrackStarted(card.externalId ?: card.id, byUser = launchedByUser)
        launchedByUser = false
    }

    private suspend fun trackListening() {
        var second = 0
        while (scope.isActive) {
            delay(1.seconds)
            val card = currentEntry()?.card ?: continue
            if (tracker.shouldCount(player.duration)) {
                val listened = tracker.takeUnsavedMs()
                historyId = app.historyRepository.registerPlay(card, listened)
                app.applicationScope.launch {
                    app.webObjectsUpdater.onHistoryChanged()
                    app.webObjectsUpdater.update(CollectionType.ArtistsForYou)
                }
            }
            second = (second + 1) % SAVE_POSITION_EVERY
            if (second == 0 && player.isPlaying) app.queueRepository.savePosition(player.currentPosition)
        }
    }

    /** Дописать дослушанное после того, как трек засчитали */
    private fun flushListened() {
        val id = historyId ?: return
        val listened = tracker.takeUnsavedMs()
        if (listened > 0L) app.applicationScope.launch { app.historyRepository.addListened(id, listened) }
    }

    /** Команды человека из приложения, уведомления и гарнитуры. Автопереходы сюда не попадают. */
    private inner class UserActionsPlayer(player: Player) : ForwardingPlayer(player) {
        override fun seekToNext() = byUser { super.seekToNext() }
        override fun seekToNextMediaItem() = byUser { super.seekToNextMediaItem() }
        override fun seekToPreviousMediaItem() = byUser { super.seekToPreviousMediaItem() }
        override fun seekTo(mediaItemIndex: Int, positionMs: Long) = byUser { super.seekTo(mediaItemIndex, positionMs) }
        override fun seekToDefaultPosition(mediaItemIndex: Int) =
            byUser { super.seekToDefaultPosition(mediaItemIndex) }

        /** «Предыдущий» включил этот же трек сначала: это тоже запуск */
        override fun seekToPrevious() {
            val before = currentMediaItem?.mediaId
            byUser { super.seekToPrevious() }
            if (before != null && currentMediaItem?.mediaId == before) {
                launchedByUser = true
                onTrackStarted()
            }
        }

        /** После ошибки плеер нужно подготовить заново */
        override fun play() {
            if (playbackState == STATE_IDLE && mediaItemCount > 0) prepare()
            super.play()
        }

        private inline fun byUser(action: () -> Unit) {
            launchedByUser = true
            action()
            launchedByUser = false
        }
    }

    // ───────────────────────────── жизненный цикл ─────────────────────────────

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // Смахнули приложение из «недавних»: если музыка не играет — сервис не нужен.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        flushListened()
        app.queueRepository.savePosition(player.currentPosition)
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun createOpenAppIntent(): PendingIntent {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}
