package com.example.garden.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.garden.Layer
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.parseArtistRef

class CreateCardViewModel(
    initialLayer: Layer.CreateCardPage
) : ViewModel() {
    var onUpdate: (Layer.CreateCardPage) -> Unit = {}

    var state by mutableStateOf(initialLayer)
        private set

    private var knownAuthors: List<String> = emptyList()

    var tempLinkingObject: ObjectData.Card? = null

    /** Авторы для поля ввода: только имена, без служебного id MusicBrainz */
    val authorsText: String
        get() = state.authorsList.toNamesText()

    /** Карточку связали с источником вручную */
    val isLinked: Boolean
        get() = when (state.cardType) {
            ElementType.AnimeCard -> state.anilibriaCardId != null
            ElementType.MangaCard -> state.mangadexCardId != null
            else -> !state.musicBrainzCardId.isNullOrBlank()
        }

    fun unlink() {
        tempLinkingObject = null
        update { copy(anilibriaCardId = null, mangadexCardId = null, musicBrainzCardId = null) }
    }

    /** Имена в поле изменились. Авторам, которых не тронули, возвращается их id. */
    fun updateAuthors(text: String) {
        if (text == authorsText) return
        val known = (state.authorsList + knownAuthors).associateBy { parseArtistRef(it).name }
        // стёртого автора могут вписать обратно
        knownAuthors = known.values.filter { parseArtistRef(it).musicBrainzId != null }
        val names = text.replace(";", ",").split(",").map { it.trim() }
        update { copy(authorsList = names.map { known[it] ?: it }) }
    }

    private fun List<String>.toNamesText(): String = joinToString(", ") { parseArtistRef(it).name }

    fun update(transform: Layer.CreateCardPage.() -> Layer.CreateCardPage) {
        state = state.transform()
        onUpdate(state)
    }

    companion object {
        fun provideFactory(layer: Layer.CreateCardPage): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CreateCardViewModel(layer) as T
                }
            }
    }
}