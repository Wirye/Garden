package com.example.garden.ui.screens.musicplayer

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.garden.R
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.repository.queue.QueueEntry
import com.example.garden.musicplayer.artistNames
import com.example.garden.ui.components.ShapesLoadingIndicator
import com.example.garden.ui.components.icons.DragHandleIco
import com.example.garden.ui.theme.spacing
import com.example.garden.utils.rememberMediaDuration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Состояние очереди. Живёт в MusicPlayerViewModel, строки приходят из БД порциями через Paging. */
@Stable
class PlayerQueueState(
    val pagingFlow: Flow<PagingData<QueueEntry>>,
    /** В конец очереди сейчас добавляются треки: в БД их ещё нет, и Paging об этом не знает */
    val isLoadingMore: StateFlow<Boolean>
) {
    /** То, что уже загружено. Отдельный список нужен, чтобы перетаскивание не ждало БД. */
    val items: SnapshotStateList<QueueEntry> = mutableStateListOf()

    /** Ключ играющего трека (подсвечивается в списке). */
    var currentKey by mutableStateOf<Long?>(null)

    /** Карточку сейчас тащат: список из БД не должен перебивать порядок под пальцем */
    var isDragging by mutableStateOf(false)

    /** Отпустили перетаскиваемую карточку */
    var onMoveFinished: (from: Int, to: Int) -> Unit = { _, _ -> }

    /** Долистали до конца очереди: нужна следующая порция рекомендаций */
    var onReachedEnd: () -> Unit = {}

    var onItemClick: (QueueEntry) -> Unit = {}

    /** Перестановка во время перетаскивания (только в UI-списке). */
    fun move(from: Int, to: Int) {
        if (from in items.indices && to in items.indices) items.add(to, items.removeAt(from))
    }

    fun sync(loaded: List<QueueEntry>) {
        if (isDragging || items.toList() == loaded) return
        items.clear()
        items.addAll(loaded)
    }
}

/**
 * Содержимое шторки «Далее». Без чипов и скроллбара. Анимацию перестановки делает библиотека reorderable.
 * Очередь пуста: показываем играющий трек и подпись, чтобы шторка не была пустой.
 */
@Composable
fun QueuePanelContent(
    queue: PlayerQueueState,
    currentTrack: ObjectData.Card.Music?,
    currentDurationMs: Long,
    colors: PlayerColors,
    startPadding: Dp,
    endPadding: Dp,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val items = queue.items
    val isLoadingMore by queue.isLoadingMore.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        queue.move(from.index, to.index)
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    val pagingItems = queue.pagingFlow.collectAsLazyPagingItems()
    val loaded = pagingItems.itemSnapshotList.items
    LaunchedEffect(loaded) { queue.sync(loaded) }

    // Открыли шторку: сразу показываем играющий трек, а не начало очереди
    var scrolledToCurrent by remember { mutableStateOf(false) }
    LaunchedEffect(items.size) {
        if (scrolledToCurrent) return@LaunchedEffect
        val index = items.indexOfFirst { it.id == queue.currentKey }
        if (index >= 0) {
            listState.scrollToItem(index)
            scrolledToCurrent = true
        }
    }

    // Почти конец списка: сначала подгружаем то, что уже есть в БД, а когда кончилось и оно, просим рекомендации
    LaunchedEffect(listState, queue) {
        snapshotFlow {
            // считаем по трекам: индикатор загрузки в конце списка не должен запускать новую догрузку
            val count = queue.items.size
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            Triple(count > 0 && last >= count - 4, count, pagingItems.loadState.append)
        }.distinctUntilChanged().filter { it.first }.collect { (_, _, append) ->
            if (pagingItems.itemCount > 0) pagingItems[pagingItems.itemCount - 1]
            if (append is LoadState.NotLoading && append.endOfPaginationReached) queue.onReachedEnd()
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = startPadding, end = endPadding, top = 4.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (items.isEmpty()) {
            if (currentTrack != null) {
                item(key = "current") {
                    QueueRow(
                        card = currentTrack,
                        knownDurationMs = currentDurationMs.takeIf { it > 0L },
                        highlighted = true,
                        dragging = false,
                        colors = colors,
                        onClick = {},
                        dragHandle = null
                    )
                }
            }
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.musicQueueEmpty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.contentVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp, horizontal = 8.dp)
                )
            }
        } else {
            items(items, key = { it.id }) { item ->
                ReorderableItem(reorderState, key = item.id) { isDragging ->
                    var startIndex by remember { mutableIntStateOf(-1) }
                    QueueRow(
                        card = item.card,
                        knownDurationMs = item.card.durationMs?.takeIf { it > 0L },
                        highlighted = item.id == queue.currentKey,
                        dragging = isDragging,
                        colors = colors,
                        onClick = { queue.onItemClick(item) },
                        dragHandle = {
                            QueueDragHandle(
                                colors = colors,
                                handle = Modifier.draggableHandle(
                                    onDragStarted = {
                                        startIndex = items.indexOfFirst { it.id == item.id }
                                        queue.isDragging = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDragStopped = {
                                        val end = items.indexOfFirst { it.id == item.id }
                                        queue.isDragging = false
                                        if (startIndex >= 0 && end >= 0 && end != startIndex) {
                                            // новый порядок придёт из БД
                                            queue.onMoveFinished(startIndex, end)
                                        } else {
                                            queue.sync(pagingItems.itemSnapshotList.items)
                                        }
                                    }
                                )
                            )
                        }
                    )
                }
            }
        }
        if (isLoadingMore) {
            item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MaterialTheme.spacing.medium)
                        .animateItem(),
                    contentAlignment = Alignment.Center
                ) {
                    ShapesLoadingIndicator(color = colors.accent)
                }
            }
        }
    }
}

@Composable
private fun QueueDragHandle(colors: PlayerColors, handle: Modifier) {
    Box(
        modifier = handle.size(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = DragHandleIco,
            contentDescription = stringResource(R.string.musicQueueDragHandle),
            tint = colors.contentVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun QueueRow(
    card: ObjectData.Card.Music,
    knownDurationMs: Long?,
    highlighted: Boolean,
    dragging: Boolean,
    colors: PlayerColors,
    onClick: () -> Unit,
    dragHandle: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val computedSeconds by rememberMediaDuration(
        if (knownDurationMs == null) (card.song as? LinkData.Device)?.path else null
    )
    val seconds = if (knownDurationMs != null) knownDurationMs / 1000L else computedSeconds
    val authors = card.artistNames().joinToString(", ")
    val subtitle = if (seconds > 0L) {
        stringResource(R.string.musicQueueSubtitle, authors, formatQueueDuration(seconds))
    } else authors
    val elevation by animateDpAsState(if (dragging) 8.dp else 0.dp, label = "queueRowElevation")
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation, shape)
            .clip(shape)
            .background(
                when {
                    dragging -> colors.content.copy(alpha = 0.16f)
                    highlighted -> colors.content.copy(alpha = 0.10f)
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = if (dragHandle != null) 0.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(card.image, Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)), maxSizePx = 192, bannerPadding = {0f})
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = card.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.contentVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        dragHandle?.invoke()
    }
}

private fun formatQueueDuration(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
