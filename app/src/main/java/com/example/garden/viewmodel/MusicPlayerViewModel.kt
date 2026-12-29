package com.example.garden.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.paging.cachedIn
import com.example.garden.App
import com.example.garden.R
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.MusicDisplayMode
import com.example.garden.musicplayer.MusicPlaybackService
import com.example.garden.musicplayer.MusicPlayerState
import com.example.garden.musicplayer.createMusicMediaSourceFactory
import com.example.garden.musicplayer.streamVideoId
import com.example.garden.musicplayer.videoUri
import com.example.garden.repository.queue.PlayableResult
import com.example.garden.repository.queue.QueueEntry
import com.example.garden.repository.queue.QueueSource
import com.example.garden.ui.screens.musicplayer.MusicVideoSync
import com.example.garden.ui.screens.musicplayer.PlayerQueueState
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.findVideoFrame
import com.example.garden.utils.isLocalId
import com.example.garden.utils.matching.isSameAs
import com.example.garden.utils.toLongId
import com.example.garden.utils.videoLink
import com.example.garden.utils.youTubeVideoId
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val POSITION_POLL_MS = 250L

/** Сколько треков проверять по кнопке «Играть»: ссылки в MusicBrainz ищутся не чаще раза в секунду */
private const val MAX_PLAYABLE_PROBES = 10

/** Трек, для которого пользователь сам ищет ссылку в YouTube Music. [onPicked] получает карточку уже со ссылкой */
class LinkRequest(val card: ObjectData.Card.Music, val onPicked: (ObjectData.Card.Music) -> Unit)

class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as App
    private val queueRepository = app.queueRepository

    private val _state = MutableStateFlow(MusicPlayerState())
    val state: StateFlow<MusicPlayerState> = _state.asStateFlow()

    /** Карточки очереди по id строки (mediaId). Обновляются вместе с БД. */
    private var cards: Map<String, ObjectData.Card.Music> = emptyMap()

    /** Поиск того, что играть, для последнего нажатия */
    private var startJob: Job? = null

    /** Трек, который запустили, но очередь с ним ещё не дошла до плеера */
    private var startingTrack: ObjectData.Card.Music? = null

    /** Тексты и клипы, найденные для треков, у которых нет своих. Ключ - externalId или id карточки */
    private val foundLyrics = HashMap<String, String>()
    private val foundVideos = HashMap<String, LinkData>()

    /** Есть ли картинка у видео YouTube. Ключ - id видео */
    private val pictures = ConcurrentHashMap<String, Boolean>()
    private var enrichJob: Job? = null
    private var enrichedKey: String? = null

    /** Кадры для треков без обложки. null: кадр ищется или его не удалось получить */
    private val videoFrames = HashMap<LinkData, ImageData?>()

    /** Обложки, которых по их адресу нет: у веб-треков адрес есть всегда, а картинка не всегда */
    private val missingImages = HashSet<ImageData>()

    private val _linkRequest = MutableStateFlow<LinkRequest?>(null)
    val linkRequest: StateFlow<LinkRequest?> = _linkRequest.asStateFlow()

    private val pending = mutableListOf<(MediaController) -> Unit>()
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    // Объявлен ДО init — иначе в init он ещё null.
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    private var videoVisible = false
    private var videoSync: MusicVideoSync? = null
    private var videoSyncUri: Uri? = null

    /** Видео, которое так и не открылось: пока играет этот трек, вместо него обложка */
    private var failedVideoUri: Uri? = null
    private val mediaSourceFactory by lazy { createMusicMediaSourceFactory(application, app.streamRepository, app.musicCache) }

    private val _videoPlayer = MutableStateFlow<ExoPlayer?>(null)
    val videoPlayer: StateFlow<ExoPlayer?> = _videoPlayer.asStateFlow()

    val queue = PlayerQueueState(queueRepository.getPaging().cachedIn(viewModelScope), queueRepository.isLoadingMore).apply {
        onItemClick = ::jumpTo
        onMoveFinished = { from, to ->
            items.getOrNull(to)?.let { viewModelScope.launch { queueRepository.move(it.id, to) } }
        }
        onReachedEnd = { queueRepository.loadMore() }
    }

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

    /** Выбор пользователя. Пока он не выбирал, показываем видео везде, где оно есть */
    private var selectedMode =
        if (uiPrefs.getBoolean("audioMode", false)) MusicDisplayMode.Audio else MusicDisplayMode.Video

    init {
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

        viewModelScope.launch {
            queueRepository.entries.collect { entries ->
                cards = entries.associate { it.id.toString() to it.card }
                controller?.let(::publish)
            }
        }
        viewModelScope.launch {
            queueRepository.currentId.collect { queue.currentKey = it }
        }
    }

    // ───────── команды ─────────

    fun setArtworkZoomed(value: Boolean) {
        _artworkZoomed = value
        uiPrefs.edit { putBoolean("artworkZoomed", value) }
    }

    fun setDisplayMode(mode: MusicDisplayMode) {
        selectedMode = mode
        failedVideoUri = null // выбрали видео ещё раз: пробуем снова
        uiPrefs.edit { putBoolean("audioMode", mode == MusicDisplayMode.Audio) }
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
        val uri = s.track?.videoUri()
        if (uri != failedVideoUri) failedVideoUri = null
        val want = videoVisible && audio != null && uri != null && uri != failedVideoUri &&
                s.displayMode == MusicDisplayMode.Video
        if (!want) {
            releaseVideo()
            return
        }
        if (videoSync != null && videoSyncUri == uri) return
        releaseVideo()
        val videoId = uri.streamVideoId()
        videoSync = MusicVideoSync(
            context = getApplication(),
            audio = audio,
            videoUri = uri,
            mediaSourceFactory = mediaSourceFactory,
            onError = { videoId?.let(app.streamRepository::invalidate) },
            onFailed = {
                failedVideoUri = uri
                // не из обработчика самого видеоплеера: он сейчас будет освобождён
                viewModelScope.launch { updateVideo() }
            }
        ).also { it.start(viewModelScope) }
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
     * Запустить первую из [candidates], которую можно проиграть. Очередь строится заново, что именно в неё встанет,
     * решает [source]. Если играть нечего, об этом скажет сообщение, а то, что играет сейчас, не прервётся.
     */
    fun playFirst(
        candidates: List<ObjectData.Card.Music>,
        source: (ObjectData.Card.Music) -> QueueSource,
        onStarted: (ObjectData.Card.Music) -> Unit
    ) {
        startJob?.cancel()
        startJob = viewModelScope.launch {
            val card = findPlayable(candidates) ?: return@launch
            play(card, source(card))
            onStarted(card)
        }
    }

    /** Запустить именно этот трек. Если ссылки нигде нет, её поищет сам пользователь. */
    fun playTrack(
        card: ObjectData.Card.Music,
        source: QueueSource,
        onStarted: (ObjectData.Card.Music) -> Unit
    ) {
        startJob?.cancel()
        startJob = viewModelScope.launch {
            val playable = resolveOrAsk(card) { playTrack(it, source, onStarted) } ?: return@launch
            play(playable, source)
            onStarted(playable)
        }
    }

    /** null: играть пока нечего, и пользователь уже знает почему */
    private suspend fun resolveOrAsk(
        card: ObjectData.Card.Music,
        onPicked: (ObjectData.Card.Music) -> Unit
    ): ObjectData.Card.Music? = when (val result = queueRepository.resolvePlayable(card)) {
        is PlayableResult.Success -> result.card
        PlayableResult.NoLink -> null.also { askForLink(card, onPicked) }
        PlayableResult.NetworkError -> null.also { app.messages.show(R.string.musicErrorNoNetwork) }
    }

    // ───────── своя ссылка ─────────

    private fun askForLink(card: ObjectData.Card.Music, onPicked: (ObjectData.Card.Music) -> Unit) {
        pause()
        _linkRequest.value = LinkRequest(card, onPicked)
    }

    /** Ссылка есть, но ведёт не туда. После выбора новой трек запускается */
    fun changeLink(card: ObjectData.Card.Music, onStarted: (ObjectData.Card.Music) -> Unit) =
        askForLink(card) { playTrack(it, QueueSource.Single, onStarted) }

    /** То же для играющего трека: очередь остаётся на месте */
    fun changeCurrentLink(card: ObjectData.Card.Music) =
        askForLink(card) { viewModelScope.launch { queueRepository.onLinkChanged(it) } }

    fun onLinkPicked(videoId: String) {
        val request = _linkRequest.value ?: return
        _linkRequest.value = null
        viewModelScope.launch {
            val card = app.trackLinkRepository.setLink(request.card, videoId)
            // клип, найденный для прежней ссылки, больше не подходит
            listOfNotNull(card.id, card.externalId).forEach { foundVideos.remove(it) }
            enrichedKey = null
            request.onPicked(card)
        }
    }

    fun dismissLinkRequest() {
        _linkRequest.value = null
    }

    fun playRadio(artist: ArtistRef, onStarted: (ObjectData.Card.Music) -> Unit) {
        startJob?.cancel()
        startJob = viewModelScope.launch {
            val card = queueRepository.findRadioTrack(artist)
            if (card == null) {
                app.messages.show(R.string.musicErrorNoRadio)
                return@launch
            }
            play(card, QueueSource.ArtistRadio(artist))
            onStarted(card)
        }
    }

    private suspend fun findPlayable(candidates: List<ObjectData.Card.Music>): ObjectData.Card.Music? {
        candidates.take(MAX_PLAYABLE_PROBES).forEach { candidate ->
            when (val result = queueRepository.resolvePlayable(candidate)) {
                is PlayableResult.Success -> return result.card
                PlayableResult.NoLink -> Unit
                PlayableResult.NetworkError -> {
                    app.messages.show(R.string.musicErrorNoNetwork)
                    return null
                }
            }
        }
        app.messages.show(R.string.musicErrorNoLink)
        return null
    }

    /**
     * Запустить трек не из очереди: она строится заново, что именно в неё встанет, решает [source].
     * [card] должна быть проверена: см. [findPlayable].
     */
    private fun play(card: ObjectData.Card.Music, source: QueueSource) {
        startingTrack = card
        _state.value = MusicPlayerState(track = card, videoFrame = videoFrameOf(card), isBuffering = true)
        // очередь загружает сервис: команда имеет смысл, только когда он уже создан
        whenConnected { viewModelScope.launch { queueRepository.start(card, source) } }
    }

    fun playNext(card: ObjectData.Card.Music) {
        viewModelScope.launch {
            val playable = resolveOrAsk(card, onPicked = ::playNext) ?: return@launch
            queueRepository.playNext(playable)
            app.messages.show(R.string.musicWillPlayNext)
        }
    }

    /** Нажатие внутри очереди только переключает текущий трек. */
    private fun jumpTo(entry: QueueEntry) = whenConnected { c ->
        val index = (0 until c.mediaItemCount).firstOrNull { c.getMediaItemAt(it).mediaId == entry.id.toString() }
        if (index != null) {
            c.seekToDefaultPosition(index)
            c.play()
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

    /** После 3 с трека возвращает в начало, как в YT Music: это умеет сам плеер. */
    fun skipPrevious() = whenConnected { it.seekToPrevious() }

    fun toggleRepeat() = whenConnected {
        it.repeatMode =
            if (it.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
    }

    /** Закрыть плеер: остановить и убрать уведомление. */
    fun close() = whenConnected { c ->
        c.stop()
        c.clearMediaItems()
        viewModelScope.launch { queueRepository.clear() }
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
        val current = id?.let { cards[it] }
        // пока новая очередь не дошла до плеера, в нём ещё прежний трек
        if (current != null && startingTrack?.isSameAs(current) == true) startingTrack = null
        val track = (startingTrack ?: current)?.enriched()
        val hasVideo = track?.videoLink().hasPicture()
        _state.value = MusicPlayerState(
            track = track,
            videoFrame = track?.let(::videoFrameOf),
            isPlaying = p.isPlaying,
            isBuffering = startingTrack != null || p.playbackState == Player.STATE_BUFFERING,
            durationMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L,
            repeatOne = p.repeatMode == Player.REPEAT_MODE_ONE,
            hasPrevious = p.hasPreviousMediaItem(),
            hasNext = p.hasNextMediaItem(),
            hasError = p.playerError != null,
            displayMode = if (hasVideo) selectedMode else MusicDisplayMode.Audio,
            hasVideo = hasVideo,
        )
        updateVideo()
        if (current != null && startingTrack == null) enrich(current, _state.value.durationMs)
    }

    private val ObjectData.Card.Music.enrichKey: String get() = externalId ?: id

    /** Карточка вместе с найденными для неё текстом и клипом. Своё у карточки всегда главнее. */
    private fun ObjectData.Card.Music.enriched(): ObjectData.Card.Music = copy(
        lyrics = lyrics?.takeIf { it.isNotBlank() } ?: foundLyrics[enrichKey],
        horizontalVideo = horizontalVideo ?: foundVideos[enrichKey]
    )

    /** Кадр вместо обложки, если её нет. Если кадр ещё не искали, он появится, когда найдётся. */
    private fun videoFrameOf(card: ObjectData.Card.Music): ImageData? {
        if (!card.image.isNull() && card.image !in missingImages) return null
        val link = card.videoLink() ?: return null
        if (link !in videoFrames) {
            videoFrames[link] = null
            viewModelScope.launch {
                videoFrames[link] = findVideoFrame(getApplication(), link) ?: return@launch
                controller?.let(::publish)
            }
        }
        return videoFrames[link]
    }

    /** По адресу обложки ничего нет */
    fun onImageMissing(image: ImageData) {
        if (missingImages.add(image)) controller?.let(::publish)
    }

    /** Файл пользователь выбрал сам, а ссылка может вести на видео без картинки */
    private fun LinkData?.hasPicture(): Boolean = when (this) {
        is LinkData.Device -> true
        is LinkData.Url -> youTubeVideoId()?.let { pictures[it] ?: app.musicCache.hasVideo(it) } == true
        else -> false
    }

    /** Потоки обычно уже получены для звука. null: узнать не удалось. */
    private suspend fun checkPicture(videoId: String): Boolean? = pictures[videoId]
        ?: true.takeIf { app.musicCache.hasVideo(videoId) }
        ?: app.streamRepository.getStreams(videoId, attempts = 1).getOrNull()?.let { it.video != null }?.also { pictures[videoId] = it }

    /** Полная проверка играющего трека: пара в MusicBrainz, клип и текст. Один раз, когда известна длительность. */
    private fun enrich(card: ObjectData.Card.Music, durationMs: Long) {
        val key = "${card.id} ${card.videoLink()}"
        if (durationMs <= 0L || enrichedKey == key) return
        enrichedKey = key
        enrichJob?.cancel()
        enrichJob = viewModelScope.launch(Dispatchers.Default) {
            launch {
                if (!card.lyrics.isNullOrBlank()) return@launch
                val lyrics = app.lyricsRepository.findLyrics(card, durationMs) ?: return@launch
                withContext(Dispatchers.Main) {
                    foundLyrics[card.enrichKey] = lyrics
                    controller?.let(::publish)
                }
            }
            launch {
                val ownLink = card.videoLink()
                val ownVideoId = ownLink.youTubeVideoId()
                if (ownVideoId != null) {
                    val hasPicture = checkPicture(ownVideoId)
                    withContext(Dispatchers.Main) { controller?.let(::publish) }
                    if (hasPicture != false) return@launch
                } else if (ownLink != null) return@launch

                val externalId = card.externalId
                    ?: (if (card.id.isLocalId()) app.matchingRepository.match(card.id.toLongId()) else null)
                    ?: return@launch
                val url = app.musicWebRepository.findYouTubeUrl(externalId).getOrNull() ?: return@launch
                val videoId = url.youTubeVideoId() ?: return@launch
                if (videoId == ownVideoId || checkPicture(videoId) != true) return@launch
                withContext(Dispatchers.Main) {
                    // после сопоставления у локальной карточки появился externalId, поэтому ключа два
                    foundVideos[card.enrichKey] = LinkData.Url(url)
                    foundVideos[externalId] = LinkData.Url(url)
                    foundLyrics[card.enrichKey]?.let { foundLyrics[externalId] = it }
                    controller?.let(::publish)
                }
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
