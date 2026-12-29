package com.example.garden.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.garden.R
import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.DownloadEntity
import com.example.garden.database.entities.DownloadTarget
import com.example.garden.database.entities.EpisodeInfo
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.repository.downloads.DownloadPlanner
import com.example.garden.repository.downloads.DownloadProgress
import com.example.garden.repository.downloads.DownloadRepository
import com.example.garden.repository.downloads.DownloadRequest
import com.example.garden.repository.downloads.TrackExporter
import com.example.garden.repository.downloads.TrackToDownload
import com.example.garden.repository.downloads.TranslationOption
import com.example.garden.repository.downloads.downloadableVariants
import com.example.garden.repository.downloads.toDownloadRequest
import com.example.garden.repository.downloads.toDownloadRequests
import com.example.garden.repository.downloads.translationOptions
import com.example.garden.repository.saved.SavedCardsRepository
import com.example.garden.utils.UserMessages
import com.example.garden.utils.getElementType
import com.example.garden.utils.isLocalId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Что спросить у пользователя, прежде чем начать скачивание */
sealed interface DownloadDialog {
    /** Узнаём, что есть у карточки в сети */
    data object Preparing : DownloadDialog

    data class ChooseTranslation(
        val card: ObjectData.Card.Manga,
        val chapters: List<ChapterInfo>,
        val options: List<TranslationOption>
    ) : DownloadDialog

    data class Confirm(
        val card: ObjectData.Card,
        val requests: List<DownloadRequest>
    ) : DownloadDialog {
        val willBecomeLocal: Boolean get() = !card.id.isLocalId()
    }
}

class DownloadsViewModel(
    private val repository: DownloadRepository,
    private val savedCardsRepository: SavedCardsRepository,
    private val exporter: TrackExporter,
    private val planner: DownloadPlanner,
    private val messages: UserMessages,
    /** Сохранение не должно прерваться вместе с экраном */
    private val applicationScope: CoroutineScope
) : ViewModel() {

    val downloads: StateFlow<List<DownloadEntity>> =
        repository.downloads.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val progress: StateFlow<Map<Long, DownloadProgress>> = repository.progress

    private val _dialog = MutableStateFlow<DownloadDialog?>(null)
    val dialog: StateFlow<DownloadDialog?> = _dialog.asStateFlow()

    private var prepareJob: Job? = null

    // ───────────────────────────── что скачать ─────────────────────────────

    /** Карточка целиком: все серии, все главы одного перевода, трек или весь альбом */
    fun download(card: ObjectData.Card) {
        when (card) {
            is ObjectData.Card.Anime -> prepare {
                val requests = planner.getEpisodes(card).getOrThrow().mapNotNull { it.toDownloadRequest() }
                confirmOrNothing(card, requests, isWhole = true)
            }

            is ObjectData.Card.Manga -> prepare { chooseTranslation(card, planner.getChapters(card).getOrThrow()) }

            is ObjectData.Card.Music -> downloadTracks(card) { listOf(planner.findLink(card).getOrThrow()) }
            is ObjectData.Card.Album -> downloadTracks(card) { planner.getTracks(card).getOrThrow() }
            is ObjectData.Card.Artist, is ObjectData.Card.Playlist -> Unit
        }
    }

    fun download(card: ObjectData.Card.Anime, episode: EpisodeInfo) {
        confirmOrNothing(card, listOfNotNull(episode.toDownloadRequest()), isWhole = false)
    }

    fun download(card: ObjectData.Card.Manga, chapter: ChapterInfo) {
        val variants = chapter.downloadableVariants()
        if (variants.size == 1) {
            confirmOrNothing(card, listOf(chapter.toDownloadRequest(variants.first())), isWhole = false)
        } else {
            chooseTranslation(card, listOf(chapter))
        }
    }

    private fun prepare(block: suspend () -> Unit) {
        prepareJob?.cancel()
        _dialog.value = DownloadDialog.Preparing
        prepareJob = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _dialog.value = null
                messages.show(R.string.musicErrorNoNetwork)
            }
        }
    }

    private fun nothingToDownload() {
        _dialog.value = null
        messages.show(R.string.downloadNothing)
    }

    /** Одна серия или глава локальной карточки начинает скачиваться сразу: терять тут нечего. */
    private fun confirmOrNothing(card: ObjectData.Card, requests: List<DownloadRequest>, isWhole: Boolean) {
        if (requests.isEmpty()) return nothingToDownload()
        val dialog = DownloadDialog.Confirm(card, requests)
        if (isWhole || dialog.willBecomeLocal) _dialog.value = dialog else start(dialog)
    }

    private fun chooseTranslation(card: ObjectData.Card.Manga, chapters: List<ChapterInfo>) {
        val options = chapters.translationOptions()
        when (options.size) {
            0 -> nothingToDownload()
            1 -> confirmOrNothing(card, chapters.toDownloadRequests(options.first()), isWhole = chapters.size > 1)
            else -> _dialog.value = DownloadDialog.ChooseTranslation(card, chapters, options)
        }
    }

    /** Музыка скачивается без вопросов. Треки без ссылки тоже попадают в загрузки и ждут её там. */
    private fun downloadTracks(card: ObjectData.Card, getTracks: suspend () -> List<TrackToDownload>) {
        messages.show(R.string.downloadPreparing)
        applicationScope.launch {
            val tracks = try {
                getTracks().filter { it.link !is LinkData.Device }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                messages.show(R.string.musicErrorNoNetwork)
                return@launch
            }
            val requests = tracks.map { track ->
                DownloadRequest(
                    link = track.link ?: LinkData.None,
                    target = if (card is ObjectData.Card.Music) DownloadTarget.Track
                    else DownloadTarget.AlbumTrack(track.card)
                )
            }
            if (requests.isEmpty()) messages.show(R.string.downloadNothing) else enqueue(card, requests)
        }
    }

    private suspend fun enqueue(card: ObjectData.Card, requests: List<DownloadRequest>) {
        val cardId = savedCardsRepository.save(card)
        repository.enqueue(cardId, card.getElementType(), card.name, requests)
        val isLinkNeeded = requests.any { it.link is LinkData.None }
        messages.show(if (isLinkNeeded) R.string.downloadNeedsLinks else R.string.downloadAdded)
    }

    // ───────────────────────────── ответы ─────────────────────────────

    fun onTranslationChosen(option: TranslationOption) {
        val dialog = _dialog.value as? DownloadDialog.ChooseTranslation ?: return
        confirmOrNothing(dialog.card, dialog.chapters.toDownloadRequests(option), isWhole = dialog.chapters.size > 1)
        // подтверждать нечего, и загрузка уже началась
        if (_dialog.value === dialog) _dialog.value = null
    }

    fun onConfirmed() {
        val dialog = _dialog.value as? DownloadDialog.Confirm ?: return
        _dialog.value = null
        start(dialog)
    }

    fun dismissDialog() {
        prepareJob?.cancel()
        _dialog.value = null
    }

    private fun start(dialog: DownloadDialog.Confirm) {
        applicationScope.launch { enqueue(dialog.card, dialog.requests) }
    }

    // ───────────────────────────── сохранение без скачивания ─────────────────────────────

    fun save(card: ObjectData.Card) {
        applicationScope.launch {
            savedCardsRepository.save(card)
            messages.show(R.string.cardSaved)
        }
    }

    /** Скачанный трек в системную папку «Музыка» */
    fun export(card: ObjectData.Card.Music) {
        applicationScope.launch {
            messages.show(if (exporter.export(card)) R.string.exportDone else R.string.exportFailed)
        }
    }

    // ───────────────────────────── список загрузок ─────────────────────────────

    fun cancel(id: Long) {
        applicationScope.launch { repository.cancel(id) }
    }

    fun cancelAll() {
        applicationScope.launch { repository.cancelAll() }
    }

    fun retry(id: Long) {
        applicationScope.launch { repository.retry(id) }
    }

    fun setLink(id: Long, link: LinkData) {
        applicationScope.launch { repository.setLink(id, link) }
    }
}
