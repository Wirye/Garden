package com.example.garden.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.garden.R
import com.example.garden.ui.components.icons.MusicNoteIco
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.bottomSheetAnimateAndDismiss
import com.example.garden.viewmodel.LyricsSearchError
import com.example.garden.viewmodel.LyricsSearchViewModel
import com.github.wirye.lrclibkt.model.LrclibTrack
import kotlin.math.abs

private class LyricsResultItem(val track: LrclibTrack, val durationMatches: Boolean)

/** Допуск при сравнении длительности файла и записи lrclib, секунды. */
private const val DURATION_TOLERANCE_S = 3.0

private fun LrclibTrack.hasSynced() = !syncedLyrics.isNullOrBlank()
private fun LrclibTrack.hasPlain() = !plainLyrics.isNullOrBlank()
private fun LrclibTrack.hasLyrics() = !instrumental && (hasSynced() || hasPlain())

private fun LrclibTrack.matchesDuration(fileSeconds: Long): Boolean {
    val d = duration ?: return false
    return fileSeconds > 0L && abs(d - fileSeconds) <= DURATION_TOLERANCE_S
}

private fun formatSeconds(totalSeconds: Long): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%d:%02d".format(m, s)
}

/**
 * Поиск текста в lrclib. Результаты, у которых длительность совпадает с файлом, идут первыми.
 * Если у записи есть и текст с таймкодами, и обычный, спрашиваем, какой вставить.
 *
 * @param onPick выбранный текст; шторка после этого закрывается сама
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSearchBottomSheet(
    trackName: String,
    artist: String?,
    fileDurationSeconds: Long,
    onPick: (lyrics: String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: LyricsSearchViewModel = viewModel(),
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val state by viewModel.state.collectAsStateWithLifecycle()
    val queryState = rememberTextFieldState(initialText = trackName)
    var pending by remember { mutableStateOf<LrclibTrack?>(null) }

    LaunchedEffect(Unit) { viewModel.searchInitial(trackName, artist) }

    val items = remember(state.results, fileDurationSeconds) {
        state.results
            .map { LyricsResultItem(it, it.matchesDuration(fileDurationSeconds)) }
            .sortedByDescending { it.durationMatches } // сортировка устойчивая: остальной порядок от сервера
    }

    val dismiss = {
        viewModel.clear()
        onDismiss()
    }
    val finish: (String) -> Unit = { text ->
        onPick(text)
        bottomSheetAnimateAndDismiss(
            coroutineScope = coroutineScope,
            sheetState = sheetState,
            onDismiss = dismiss
        )
    }
    val choose: (LrclibTrack) -> Unit = { track ->
        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
        when {
            track.hasSynced() && track.hasPlain() -> pending = track
            track.hasSynced() -> finish(track.syncedLyrics.orEmpty())
            track.hasPlain() -> finish(track.plainLyrics.orEmpty())
        }
    }

    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blockGestures()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = stringResource(R.string.lyricsSearchTitle),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    state = queryState,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.Search),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = SearchIco,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                        )
                    },
                    onKeyboardAction = { _ ->
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        viewModel.searchFreeText(queryState.text.toString())
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    lineLimits = TextFieldLineLimits.SingleLine
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.isLoading -> CircularProgressIndicator()

                        state.error != null -> CenteredMessage(
                            stringResource(
                                when (state.error) {
                                    LyricsSearchError.Server -> R.string.lyricsSearchErrorServer
                                    LyricsSearchError.Validation -> R.string.lyricsSearchErrorValidation
                                    else -> R.string.lyricsSearchErrorNetwork
                                }
                            )
                        )

                        state.searched && items.isEmpty() ->
                            CenteredMessage(stringResource(R.string.lyricsSearchEmpty))

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                            contentPadding = PaddingValues(bottom = MaterialTheme.dimens.minButtonHeight)
                        ) {
                            items(items, key = { it.track.id }) { item ->
                                LyricsResultRow(item = item, onClick = { choose(item.track) })
                            }
                        }
                    }
                }
            }
        }
    }

    pending?.let { track ->
        DialogWithChoice(
            title = stringResource(R.string.lyricsChooseType),
            message = stringResource(R.string.lyricsChooseTypeMessage, track.trackName),
            confirmButtonTitle = stringResource(R.string.lyricsSynced),
            dismissButtonTitle = stringResource(R.string.lyricsPlain),
            onConfirm = {
                pending = null
                finish(track.syncedLyrics.orEmpty())
            },
            onDismiss = {
                pending = null
                finish(track.plainLyrics.orEmpty())
            },
            onDismissRequest = { pending = null } // нажатие вне диалога ничего не выбирает
        )
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(MaterialTheme.spacing.medium)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricsResultRow(item: LyricsResultItem, onClick: () -> Unit) {
    val track = item.track
    val enabled = track.hasLyrics()
    val subtitle = listOfNotNull(
        track.artistName.takeIf { it.isNotBlank() },
        track.albumName?.takeIf { it.isNotBlank() },
        track.duration?.let { formatSeconds(it.toLong()) }
    ).joinToString(" • ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // lrclib не отдаёт обложки, поэтому иконка
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MusicNoteIco,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
            )
        }
        Spacer(Modifier.width(MaterialTheme.spacing.small))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.trackName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (track.instrumental) LyricsTag(stringResource(R.string.lyricsTagInstrumental), false)
                if (track.hasSynced()) LyricsTag(stringResource(R.string.lyricsSynced), false)
                if (track.hasPlain()) LyricsTag(stringResource(R.string.lyricsPlain), false)
                if (item.durationMatches) LyricsTag(stringResource(R.string.lyricsTagDurationMatch), true)
            }
        }
    }
}

@Composable
private fun LyricsTag(text: String, highlighted: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (highlighted) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}
