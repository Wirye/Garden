package com.example.garden.viewmodel

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.garden.Layer
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.PageType

class LayersViewModel(
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val KEY_BACK_STACK = "key_layers_back_stack"
        private const val KEY_MAIN_PAGES_STACK = "key_main_pages_stack"
    }

    val mainPagesStack: SnapshotStateList<PageType> = mutableStateListOf<PageType>().apply {
        val restoredStack = savedStateHandle.get<ArrayList<PageType>>(KEY_MAIN_PAGES_STACK)
        if (!restoredStack.isNullOrEmpty()) {
            addAll(restoredStack)
        } else {
            add(PageType.Home)
        }
    }

    var musicPlayerLayer by mutableStateOf<Layer.MusicPlayer?>(null)
        private set

    val isMusicPlayerExpanded: Boolean
        get() = backStack.any { it is Layer.MusicPlayer }

    val backStack: SnapshotStateList<Layer> = mutableStateListOf<Layer>().apply {
        val restoredStack = savedStateHandle.get<ArrayList<Layer>>(KEY_BACK_STACK)
        if (!restoredStack.isNullOrEmpty()) {
            addAll(restoredStack)
        } else {
            add(Layer.MainPage(PageType.Home, mutableMapOf(), 0))
        }
    }

    private fun persistStack() {
        savedStateHandle[KEY_BACK_STACK] = ArrayList(backStack)
    }
    private fun persistMainPagesStack() {
        savedStateHandle[KEY_MAIN_PAGES_STACK] = ArrayList(mainPagesStack)
    }


    fun openLayer(layer: Layer) {
        when (layer) {
            is Layer.MainPage -> {
                val pageId = layer.page
                val isLayerAlreadyExist = backStack.any { it is Layer.MainPage && it.page == pageId }
                if (isLayerAlreadyExist) {
                    val index = backStack.indexOfFirst { it is Layer.MainPage && it.page == pageId }
                    val layer = backStack[index]
                    backStack.add(layer)
                    backStack.removeAt(index)
                } else {
                    backStack.add(layer)
                }
                mainPagesStack.add(pageId)
                persistMainPagesStack()
            }

            is Layer.MusicPlayer -> {
                musicPlayerLayer = layer
                backStack.removeAll { it is Layer.MusicPlayer }
                backStack.add(layer)
            }

            else -> {
                backStack.add(layer)
            }
        }

        if (layer !is Layer.MusicPlayer) {
            collapseMusicPlayer()
        }
        persistStack()

    }

    fun removeLayerById(layerId: Long) {
        val index = backStack.indexOfFirst { it.id == layerId }
        if (index != -1) {
            backStack.removeAt(index)
            persistStack()
        }
    }

    fun popLayer(): Boolean {
        if ((backStack.firstOrNull { it !is Layer.MainPage } != null) || (mainPagesStack.size > 1)) {
            val isMainPage = backStack.last() is Layer.MainPage
            if (isMainPage) {
                mainPagesStack.removeAt(mainPagesStack.lastIndex)
                val lastMainPage = mainPagesStack.last()
                val isLastMainPageAlreadyExist = backStack.any { it is Layer.MainPage && it.page == lastMainPage }
                if (isLastMainPageAlreadyExist) {
                    val lastMainPageLayer = backStack.first { it is Layer.MainPage && it.page == lastMainPage }
                    val mainPageLayer = backStack.last()
                    val index = backStack.indexOf(lastMainPageLayer)
                    backStack[index] = mainPageLayer
                    backStack[backStack.lastIndex] = lastMainPageLayer
                } else {
                    val lastMainPageLayer = Layer.MainPage(lastMainPage, mutableMapOf(), 0)
                    backStack.add(lastMainPageLayer)
                }
                persistMainPagesStack()
            } else {
                if (isMusicPlayerExpanded) {
                    collapseMusicPlayer()
                } else {
                    backStack.removeAt(backStack.lastIndex)
                }
            }
            persistStack()
            return true
        }
        return false
    }

    fun closeMusicPlayer() {
        backStack.removeAll { it is Layer.MusicPlayer }
        persistStack()
        musicPlayerLayer = null
    }

    /** Очередь пережила перезапуск приложения: показываем свёрнутый плеер. */
    fun restoreMusicPlayer(card: ObjectData.Card.Music) {
        if (musicPlayerLayer == null) musicPlayerLayer = Layer.MusicPlayer(card)
    }

    fun collapseMusicPlayer() {
        if (backStack.removeAll { it is Layer.MusicPlayer }) persistStack()
    }

    /** Развернуть из мини/капсулы. Тот же слой (тот же id): трек не перезапускается. */
    fun expandMusicPlayer() {
        val layer = musicPlayerLayer ?: return
        if (backStack.any { it is Layer.MusicPlayer }) return
        backStack.add(layer)
        persistStack()
    }
}
