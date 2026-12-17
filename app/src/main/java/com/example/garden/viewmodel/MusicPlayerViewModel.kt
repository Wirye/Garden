package com.example.garden.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.MusicDisplayMode
import com.example.garden.musicplayer.MusicPlaybackService
import com.example.garden.musicplayer.MusicPlayerState
import com.example.garden.musicplayer.MusicTrackResolver
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.ui.screens.musicplayer.MusicVideoSync
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.content.edit
import com.example.garden.ui.screens.musicplayer.PlayerQueueState

private const val POSITION_POLL_MS = 250L
private const val RESTART_THRESHOLD_MS = 3_000L // «предыдущий» после 3 с трека — в начало, как в YT Music

class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(MusicPlayerState())
    val state: StateFlow<MusicPlayerState> = _state.asStateFlow()

    /** Подставится вместе с очередью из БД; пока карточки берутся из кэша play(). */
    var trackResolver: MusicTrackResolver? = null

    private val cards = HashMap<String, ObjectData.Card.Music>()
    private val pending = mutableListOf<(MediaController) -> Unit>()
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    // Объявлен ДО init — иначе в init он ещё null.
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    private var selectedMode = MusicDisplayMode.Audio
    private var videoVisible = false
    private var videoSync: MusicVideoSync? = null
    private var videoSyncUri: Uri? = null

    private val _videoPlayer = MutableStateFlow<ExoPlayer?>(null)
    val videoPlayer: StateFlow<ExoPlayer?> = _videoPlayer.asStateFlow()

    val queue = PlayerQueueState()

    /** Позиция отдельным потоком — чтобы тик 4 раза в секунду перерисовывал только прогресс-бар/текст. */
    val positionMs: StateFlow<Long> = flow {
        while (true) {
            emit(controller?.currentPosition?.coerceAtLeast(0L) ?: 0L)
            delay(POSITION_POLL_MS.milliseconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    private val uiPrefs = getApplication<Application>()
        .getSharedPreferences("music_player_ui", Context.MODE_PRIVATE)

    /** Увеличена ли обложка/видео в развёрнутом Portrait. Хранится вечно, как настройка. */
    private var _artworkZoomed by mutableStateOf(uiPrefs.getBoolean("artworkZoomed", false))

    /** Увеличена ли обложка/видео в развёрнутом Portrait. Хранится вечно, как настройка. */
    val artworkZoomed: Boolean get() = _artworkZoomed

    init {
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, MusicPlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(playerListener)
            publish(c)
            pending.toList().also { pending.clear() }.forEach { it(c) }
        }, ContextCompat.getMainExecutor(app))
    }

    // ───────── команды ─────────

    fun setArtworkZoomed(value: Boolean) {
        _artworkZoomed = value
        uiPrefs.edit { putBoolean("artworkZoomed", value) }
    }

    fun setDisplayMode(mode: MusicDisplayMode) {
        selectedMode = mode
        controller?.let(::publish)
    }

    /** Хост сообщает, что видео сейчас на экране (мини/развёрнутый, экран включён). */
    fun setVideoVisible(visible: Boolean) {
        videoVisible = visible
        updateVideo()
    }

    private fun updateVideo() {
        val audio = controller
        val s = _state.value
        val uri = (s.track?.horizontalVideo as? LinkData.Device)?.path?.let(::deviceUri)
        val want = videoVisible && audio != null && uri != null && s.displayMode == MusicDisplayMode.Video
        if (!want) {
            releaseVideo()
            return
        }
        if (videoSync != null && videoSyncUri == uri) return
        releaseVideo()
        videoSync = MusicVideoSync(getApplication(), audio, uri).also { it.start(viewModelScope) }
        videoSyncUri = uri
        _videoPlayer.value = videoSync?.player
    }

    private fun releaseVideo() {
        _videoPlayer.value = null // сначала убираем из UI, потом освобождаем
        videoSync?.release()
        videoSync = null
        videoSyncUri = null
    }

    /**
     * Запускает трек. Тот же трек уже в плеере — не перезапускает, а продолжает.
     * startPositionMs / playWhenReady нужны для восстановления состояния без автозапуска.
     */
    fun play(card: ObjectData.Card.Music, startPositionMs: Long = 0L, playWhenReady: Boolean = true) {
        cards[card.id] = card
        val item = card.toMediaItem()
        if (item == null) {
            _state.value = MusicPlayerState(track = card, hasError = true)
            return
        }
        whenConnected { c ->
            if (c.currentMediaItem?.mediaId == card.id) {
                if (c.playbackState == Player.STATE_ENDED) c.seekTo(0L)
                if (playWhenReady) c.play()
            } else {
                c.setMediaItem(item, startPositionMs)
                c.prepare()
                c.playWhenReady = playWhenReady
            }
            publish(c)
        }
    }

    fun togglePlay() = whenConnected { if (it.isPlaying) it.pause() else it.play() }
    fun pause() = whenConnected { it.pause() }

    fun seekTo(ms: Long) = whenConnected { it.seekTo(ms.coerceAtLeast(0L)) }

    fun seekBy(deltaMs: Long) = whenConnected { c ->
        val dur = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0L, dur))
    }

    fun skipNext() = whenConnected { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }

    fun skipPrevious() = whenConnected { c ->
        if (c.currentPosition > RESTART_THRESHOLD_MS || !c.hasPreviousMediaItem()) c.seekTo(0L)
        else c.seekToPreviousMediaItem()
    }

    fun toggleRepeat() = whenConnected {
        it.repeatMode =
            if (it.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
    }

    /** Закрыть плеер: остановить и убрать уведомление. */
    fun close() = whenConnected { c ->
        c.stop()
        c.clearMediaItems()
        _state.value = MusicPlayerState(repeatOne = c.repeatMode == Player.REPEAT_MODE_ONE)
        updateVideo()
    }

    // ───────── внутреннее ─────────

    private fun whenConnected(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else pending += block
    }

    private fun publish(p: Player) {
        val id = p.currentMediaItem?.mediaId?.takeIf { it.isNotEmpty() }
        val track = id?.let { cards[it] }
        if (id != null && track == null) resolveMissing(id)
        val hasVideo = track?.horizontalVideo is LinkData.Device
        _state.value = MusicPlayerState(
            track = track,
            isPlaying = p.isPlaying,
            isBuffering = p.playbackState == Player.STATE_BUFFERING,
            durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L,
            repeatOne = p.repeatMode == Player.REPEAT_MODE_ONE,
            hasPrevious = p.hasPreviousMediaItem(),
            hasNext = p.hasNextMediaItem(),
            hasError = p.playerError != null,
            displayMode = if (hasVideo) selectedMode else MusicDisplayMode.Audio,
        )
        updateVideo()
    }

    private fun resolveMissing(id: String) {
        val resolver = trackResolver ?: return
        viewModelScope.launch {
            resolver.resolve(id)?.let { card ->
                cards[id] = card
                controller?.let(::publish)
            }
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        releaseVideo()
        super.onCleared()
    }
}

// ───────── карточка → MediaItem ─────────

private fun ObjectData.Card.Music.toMediaItem(): MediaItem? {
    // Пока только локальные файлы. Web-источники (MusicBrainz и т.п.) добавим отдельным этапом.
    val uri = (song as? LinkData.Device)?.path?.let(::deviceUri) ?: return null

    val artist = authors.map { parseArtistRef(it).name }
        .ifEmpty { listOf(parseArtistRef(author).name) }
        .filter { it.isNotBlank() }
        .joinToString(", ")

    val metadata = MediaMetadata.Builder()
        .setTitle(name)
        .setArtist(artist)
        .setArtworkUri(image.toUriOrNull())
        .setIsPlayable(true)
        .build()

    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(uri)
        .setMediaMetadata(metadata)
        .build()
}

private fun ImageData.toUriOrNull(): Uri? = when (this) {
    is ImageData.Device -> deviceUri(path)
    is ImageData.Url -> url.toUri()
    is ImageData.Resource -> null
}

private fun deviceUri(path: String): Uri =
    if (path.startsWith("/")) Uri.fromFile(java.io.File(path)) else path.toUri()
