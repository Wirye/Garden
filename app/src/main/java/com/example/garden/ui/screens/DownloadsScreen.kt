package com.example.garden.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.R
import com.example.garden.database.entities.DownloadEntity
import com.example.garden.database.entities.DownloadState
import com.example.garden.database.entities.DownloadTarget
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.icons.CloseIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.viewmodel.DownloadsViewModel
import kotlin.math.roundToInt

@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    onClose: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()

    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val horizontal = MaterialTheme.spacing.screenHorizontal

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .blockGestures(),
        contentPadding = PaddingValues(
            top = insets.calculateTopPadding() + horizontal,
            bottom = insets.calculateBottomPadding() + MaterialTheme.spacing.extraLarge,
            start = insets.calculateStartPadding(layoutDirection) + horizontal,
            end = insets.calculateEndPadding(layoutDirection) + horizontal
        ),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
    ) {
        item(key = "topBar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
            ) {
                CloseButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClose()
                    }
                )
                Text(
                    text = stringResource(R.string.downloadsTitle),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                if (downloads.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            viewModel.cancelAll()
                        }
                    ) {
                        Text(text = stringResource(R.string.downloadCancelAll))
                    }
                }
            }
        }

        if (downloads.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.nothingIsHere),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        items(downloads, key = { it.id }) { download ->
            DownloadRow(
                download = download,
                progress = progress[download.id],
                onCancel = { viewModel.cancel(download.id) },
                onRetry = { viewModel.retry(download.id) }
            )
        }
    }
}

@Composable
private fun DownloadRow(
    download: DownloadEntity,
    progress: Float?,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isFailed = download.state == DownloadState.Failed

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall)
        ) {
            Text(
                text = download.title.ifEmpty { stringResource(R.string.withoutName) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val state = when (download.state) {
                DownloadState.Queued -> stringResource(R.string.downloadQueued)
                DownloadState.Failed -> download.error?.ifEmpty { null } ?: stringResource(R.string.downloadFailed)
                DownloadState.Running -> if (progress == null) stringResource(R.string.downloadStarting)
                else stringResource(R.string.downloadPercent, (progress * 100).roundToInt())
            }
            val target = download.target.title()
            Text(
                text = if (target == null) state else stringResource(R.string.textWithDot, target, state),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (isFailed) 4 else 1,
                overflow = TextOverflow.Ellipsis
            )

            if (download.state == DownloadState.Running) {
                Box(modifier = Modifier.padding(top = MaterialTheme.spacing.extraSmall)) {
                    if (progress == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        if (isFailed) {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onRetry()
                }
            ) {
                Text(text = stringResource(R.string.downloadRetry))
            }
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onCancel()
            }
        ) {
            Icon(
                imageVector = CloseIco,
                contentDescription = stringResource(R.string.Cancel),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
            )
        }
    }
}

/** null: скачивается сама карточка, и её название уже написано */
@Composable
private fun DownloadTarget.title(): String? = when (this) {
    is DownloadTarget.Episode -> "${stringResource(R.string.Episode)} $position"
    is DownloadTarget.Chapter -> "${stringResource(R.string.Chapter)} ${number ?: position}"
    is DownloadTarget.AlbumTrack -> card.name
    is DownloadTarget.Track -> null
}
