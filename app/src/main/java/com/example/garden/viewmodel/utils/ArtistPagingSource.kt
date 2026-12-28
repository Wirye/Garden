package com.example.garden.viewmodel.utils

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.example.garden.database.entities.ObjectData
import com.example.garden.utils.matching.isSameAs
import kotlinx.coroutines.CancellationException

/** Порция из сети. @param nextOffset откуда продолжать или null, если это конец */
data class WebPage(val cards: List<ObjectData.Card>, val nextOffset: Int?)

/**
 * Первая страница: локальные и самые популярные карточки, дальше всё остальное из MusicBrainz.
 * То, что уже показано, второй раз не приходит.
 */
class ArtistPagingSource(
    private val first: suspend () -> List<ObjectData.Card>,
    private val next: suspend (offset: Int) -> WebPage?
) : PagingSource<Int, ObjectData.Card>() {

    private val shown = mutableListOf<ObjectData.Card>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, ObjectData.Card> = try {
        val offset = params.key
        if (offset == null) {
            val cards = first()
            shown += cards
            LoadResult.Page(data = cards, prevKey = null, nextKey = 0)
        } else {
            val page = next(offset)
            val cards = page?.cards.orEmpty().filter { card -> shown.none { it.isSameAs(card) } }
            shown += cards
            LoadResult.Page(data = cards, prevKey = null, nextKey = page?.nextOffset)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LoadResult.Error(e)
    }

    // список всегда собирается с начала: порядок зависит от первой страницы
    override fun getRefreshKey(state: PagingState<Int, ObjectData.Card>): Int? = null
}
