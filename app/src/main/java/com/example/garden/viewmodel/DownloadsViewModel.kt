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
import com.example.garden.repository.downloads.DownloadRepository
import com.example.garden.repository.downloads.DownloadRequest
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

    /** У части треков ссылок не нашлось: их можно вписать или пропустить */
    data class FillLinks(
        val card: ObjectData.Card,
        val found: List<TrackToDownload>,
        val missing: List<TrackToDownload>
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
    private val planner: DownloadPlanner,
    private val messages: UserMessages,
    /** Сохранение не должно прерваться вместе с экраном */
    private val applicationScope: CoroutineScope
) : ViewModel() {

    val downloads: StateFlow<List<DownloadEntity>> =
        repository.downloads.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val progress: StateFlow<Map<Long, Float>> = repository.progress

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

            is ObjectData.Card.Music -> prepare {
                val track = planner.findLink(card).getOrThrow()
                if (track.link is LinkData.Device) nothingToDownload() else fillLinks(card, listOf(track))
            }

            is ObjectData.Card.Album -> prepare { fillLinks(card, planner.getTracks(card).getOrThrow()) }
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

    private fun fillLinks(card: ObjectData.Card, tracks: List<TrackToDownload>) {
        val (found, missing) = tracks.partition { it.link != null }
        if (missing.isEmpty()) confirmOrNothing(card, found.toRequests(card), isWhole = card is ObjectData.Card.Album)
        else _dialog.value = DownloadDialog.FillLinks(card, found, missing)
    }

    private fun List<TrackToDownload>.toRequests(card: ObjectData.Card): List<DownloadRequest> = mapNotNull { track ->
        val link = track.link ?: return@mapNotNull null
        DownloadRequest(
            link = link,
            target = if (card is ObjectData.Card.Music) DownloadTarget.Track
            else DownloadTarget.AlbumTrack(track.card.copy(song = link))
        )
    }

    // ───────────────────────────── ответы ─────────────────────────────

    fun onTranslationChosen(option: TranslationOption) {
        val dialog = _dialog.value as? DownloadDialog.ChooseTranslation ?: return
        confirmOrNothing(dialog.card, dialog.chapters.toDownloadRequests(option), isWhole = dialog.chapters.size > 1)
        // подтверждать нечего, и загрузка уже началась
        if (_dialog.value === dialog) _dialog.value = null
    }

    /** @param links по id карточки трека; трек без ссылки не скачивается */
    fun onLinksFilled(links: Map<String, LinkData>) {
        val dialog = _dialog.value as? DownloadDialog.FillLinks ?: return
        val filled = dialog.missing.mapNotNull { track -> links[track.card.id]?.let { track.copy(link = it) } }
        val requests = (dialog.found + filled).toRequests(dialog.card)
        if (requests.isEmpty()) nothingToDownload() else _dialog.value = DownloadDialog.Confirm(dialog.card, requests)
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
        applicationScope.launch {
            val cardId = savedCardsRepository.save(dialog.card)
            repository.enqueue(cardId, dialog.card.getElementType(), dialog.card.name, dialog.requests)
            messages.show(R.string.downloadAdded)
        }
    }

    // ───────────────────────────── сохранение без скачивания ─────────────────────────────

    fun save(card: ObjectData.Card) {
        applicationScope.launch {
            savedCardsRepository.save(card)
            messages.show(R.string.cardSaved)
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
}
