package com.example.garden.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.R
import com.example.garden.database.entities.DownloadTarget
import com.example.garden.repository.downloads.DownloadRequest
import com.example.garden.repository.downloads.TranslationOption
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.viewmodel.DownloadDialog
import com.example.garden.viewmodel.DownloadsViewModel

/** Вопросы перед скачиванием. Рисуются поверх всех страниц: скачать можно почти отовсюду. */
@Composable
fun DownloadDialogs(viewModel: DownloadsViewModel) {
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()

    when (val current = dialog) {
        null -> Unit
        DownloadDialog.Preparing -> PreparingDialog(onDismiss = viewModel::dismissDialog)
        is DownloadDialog.ChooseTranslation -> TranslationDialog(
            options = current.options,
            onChoose = viewModel::onTranslationChosen,
            onDismiss = viewModel::dismissDialog
        )

        is DownloadDialog.Confirm -> DialogWithChoice(
            title = stringResource(R.string.downloadConfirmTitle),
            message = listOfNotNull(
                if (current.willBecomeLocal) stringResource(R.string.downloadWillBecomeLocal) else null,
                current.requests.countText()
            ).joinToString("\n"),
            confirmButtonTitle = stringResource(R.string.download),
            dismissButtonTitle = stringResource(R.string.Cancel),
            onConfirm = viewModel::onConfirmed,
            onDismiss = viewModel::dismissDialog
        )
    }
}

/** Для одной серии, главы или трека количество очевидно. */
@Composable
private fun List<DownloadRequest>.countText(): String? {
    if (size < 2) return null
    val countId = when (first().target) {
        is DownloadTarget.Episode -> R.plurals.episodesCount
        is DownloadTarget.Chapter -> R.plurals.chaptersCount
        is DownloadTarget.Track, is DownloadTarget.AlbumTrack -> R.plurals.tracksCount
    }
    return stringResource(R.string.downloadCount, pluralStringResource(countId, size, size))
}

@Composable
private fun PreparingDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.downloadPreparing)) },
        text = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ShapesLoadingIndicator() }
        },
        confirmButton = {},
        dismissButton = { DialogButton(text = stringResource(R.string.Cancel), onClick = onDismiss) }
    )
}

@Composable
private fun TranslationDialog(
    options: List<TranslationOption>,
    onChoose: (TranslationOption) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.downloadChooseTranslation)) },
        text = {
            LazyColumn {
                items(options) { option ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onChoose(option)
                            }
                            .heightIn(min = MaterialTheme.dimens.minTouchTarget)
                            .padding(MaterialTheme.spacing.small),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(
                                R.string.textWithDot,
                                option.language.uppercase(),
                                option.group ?: stringResource(R.string.downloadAnyTeam)
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pluralStringResource(R.plurals.chaptersCount, option.chaptersCount, option.chaptersCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { DialogButton(text = stringResource(R.string.Cancel), onClick = onDismiss) }
    )
}

@Composable
private fun DialogButton(text: String, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    TextButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        }
    ) {
        Text(text = text)
    }
}
