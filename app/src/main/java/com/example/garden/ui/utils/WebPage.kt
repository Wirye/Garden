package com.example.garden.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.garden.viewmodel.WebPageState
import kotlinx.coroutines.flow.Flow

/** Содержимое страницы из сети, которое можно запросить заново */
@Stable
class WebPage<T : WebPageState>(initial: T) {
    var state by mutableStateOf(initial)
        internal set

    var isRefreshing by mutableStateOf(false)
        internal set

    internal var refreshCount by mutableIntStateOf(0)

    fun refresh() {
        if (isRefreshing) return
        isRefreshing = true
        refreshCount++
    }
}

/**
 * @param key когда меняется, страница загружается заново
 * @param load refresh: не брать запомненные ответы
 */
@Composable
fun <T : WebPageState> rememberWebPage(key: Any?, initial: T, load: (refresh: Boolean) -> Flow<T>): WebPage<T> {
    val page = remember { WebPage(initial) }

    LaunchedEffect(key, page.refreshCount) {
        val isRefresh = page.isRefreshing
        load(isRefresh).collect { new ->
            // пока страница обновляется, на экране остаётся то, что уже было; если сеть не ответила, тоже
            val keepOld = isRefresh && (new.isLoading || (new.isFailed && !page.state.isFailed))
            if (!keepOld) page.state = new
        }
        page.isRefreshing = false
    }

    return page
}
