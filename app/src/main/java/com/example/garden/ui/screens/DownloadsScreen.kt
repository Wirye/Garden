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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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
import com.example.garden.database.entities.LinkData
import com.example.garden.repository.downloads.DownloadProgress
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.YouTubeLinkField
import com.example.garden.ui.components.icons.CloseIco
import com.example.garden.ui.components.icons.DownloadIco2
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.utils.youTubeVideoId
import com.example.garden.viewmodel.DownloadsViewModel
import kotlin.math.roundToInt
import android.text.format.Formatter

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

        // сначала то, что ждёт пользователя
        items(downloads.sortedBy { it.state != DownloadState.NeedsLink }, key = { it.id }) { download ->
            Column {
                DownloadRow(
                    download = download,
                    progress = progress[download.id],
                    onCancel = { viewModel.cancel(download.id) },
                    onRetry = { viewModel.retry(download.id) }
                )
                if (download.isLinkEditable) {
                    LinkRow(link = download.link, onDownload = { viewModel.setLink(download.id, it) })
                }
            }
        }
    }
}

/** Ссылку на трек можно вписать, если её не нашлось, и заменить, если по ней не скачалось */
private val DownloadEntity.isLinkEditable: Boolean
    get() = when (target) {
        is DownloadTarget.Track, is DownloadTarget.AlbumTrack ->
            state == DownloadState.NeedsLink || state == DownloadState.Failed

        is DownloadTarget.Episode, is DownloadTarget.Chapter -> false
    }

@Composable
private fun LinkRow(link: LinkData, onDownload: (LinkData) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    var newLink by remember(link) { mutableStateOf<LinkData?>(link) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
    ) {
        YouTubeLinkField(
            label = stringResource(R.string.youTubeTrackLink),
            link = newLink,
            modifier = Modifier.weight(1f),
            onLinkChange = { newLink = it }
        )
        val isReady = newLink.youTubeVideoId() != null && newLink != link
        IconButton(
            enabled = isReady,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                focusManager.clearFocus()
                newLink?.let(onDownload)
            }
        ) {
            Icon(
                imageVector = DownloadIco2,
                contentDescription = stringResource(R.string.download),
                tint = if (isReady) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
            )
        }
    }
}

@Composable
private fun DownloadRow(
    download: DownloadEntity,
    progress: DownloadProgress?,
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
                DownloadState.NeedsLink -> stringResource(R.string.downloadNeedsLink)
                DownloadState.Failed -> download.error?.ifEmpty { null } ?: stringResource(R.string.downloadFailed)
                DownloadState.Running -> if (progress == null) stringResource(R.string.downloadStarting)
                else progress.text()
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
                    else LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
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

/** Процент и вес файла, если он уже известен */
@Composable
private fun DownloadProgress.text(): String {
    val percent = (fraction * 100).roundToInt()
    val size = totalBytes?.let { Formatter.formatShortFileSize(LocalContext.current, it) }
        ?: return stringResource(R.string.downloadPercent, percent)
    return stringResource(if (isEstimated) R.string.downloadPercentOfAbout else R.string.downloadPercentOf, percent, size)
}

/** null: скачивается сама карточка, и её название уже написано */
@Composable
private fun DownloadTarget.title(): String? = when (this) {
    is DownloadTarget.Episode -> "${stringResource(R.string.Episode)} $position"
    is DownloadTarget.Chapter -> "${stringResource(R.string.Chapter)} ${number ?: position}"
    is DownloadTarget.AlbumTrack -> card.name
    is DownloadTarget.Track -> null
}
