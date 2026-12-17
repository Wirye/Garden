package com.example.garden.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.garden.LrclibClient
import com.github.wirye.lrclibkt.exception.LrclibException
import com.github.wirye.lrclibkt.model.LrclibTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LyricsSearchError { Network, Server, Validation }

data class LyricsSearchState(
    val isLoading: Boolean = false,
    val results: List<LrclibTrack> = emptyList(),
    val error: LyricsSearchError? = null,
    val searched: Boolean = false, // был хотя бы один поиск: отличает «пусто» от «ещё не искали»
)

class LyricsSearchViewModel : ViewModel() {
    private val _state = MutableStateFlow(LyricsSearchState())
    val state: StateFlow<LyricsSearchState> = _state.asStateFlow()

    private var job: Job? = null
    private var started = false

    /** Первый поиск при открытии шторки: по названию и автору, если пусто - по одному названию. */
    fun searchInitial(trackName: String, artist: String?) {
        if (started || trackName.isBlank()) return
        started = true
        launchSearch {
            val exact = LrclibClient.search.searchList(trackName = trackName, artist = artist)
            if (exact.getOrNull()?.isEmpty() == true) {
                LrclibClient.search.searchList(keyword = trackName)
            } else {
                exact
            }
        }
    }

    /** Свободный запрос из поля ввода. */
    fun searchFreeText(query: String) {
        if (query.isBlank()) return
        started = true
        launchSearch { LrclibClient.search.searchList(keyword = query.trim()) }
    }

    /** Вызывать при закрытии шторки. */
    fun clear() {
        job?.cancel()
        started = false
        _state.value = LyricsSearchState()
    }

    private fun launchSearch(block: suspend () -> Result<List<LrclibTrack>>) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            block()
                .onSuccess { list ->
                    _state.value = LyricsSearchState(results = list, searched = true)
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _state.value = LyricsSearchState(error = e.toSearchError(), searched = true)
                }
        }
    }

    private fun Throwable.toSearchError() = when (this) {
        is LrclibException.ServerErrorException -> LyricsSearchError.Server
        is LrclibException.ValidationErrorException -> LyricsSearchError.Validation
        else -> LyricsSearchError.Network
    }
}
