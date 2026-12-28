package com.example.garden.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.garden.R
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.artistNames
import com.example.garden.ui.components.icons.MoreVertIco
import com.example.garden.ui.screens.musicplayer.formatPlayerTime
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.formatAuthors
import com.example.garden.utils.isUnavailable

/**
 * Строка списка на странице артиста, альбома и плейлиста.
 *
 * @param number номер в списке или null, если нумерация не нужна
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    card: ObjectData.Card,
    modifier: Modifier = Modifier,
    number: Int? = null,
    showImage: Boolean = false,
    extraActions: List<CardExtraAction> = emptyList(),
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    var isExtraOptionsExpanded by remember { mutableStateOf(false) }
    if (isExtraOptionsExpanded) {
        CardExtraOptions(
            onDismiss = { isExtraOptionsExpanded = false },
            onCardDelete = {},
            onCardEdit = {},
            isSupportEditing = false,
            isSupportDeleting = false,
            extraActions = extraActions
        )
    }

    fun openExtraOptions() {
        if (extraActions.isEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        isExtraOptionsExpanded = true
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onLongClick = ::openExtraOptions,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
            )
            .alpha(if (card.isUnavailable) 0.38f else 1f)
            .heightIn(min = MaterialTheme.dimens.minTouchTarget)
            .padding(
                start = MaterialTheme.spacing.small,
                top = MaterialTheme.spacing.small,
                bottom = MaterialTheme.spacing.small
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
    ) {
        if (number != null) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.width(MaterialTheme.dimens.trackNumberWidth)
            )
        }

        if (showImage) {
            AppAsyncImage(
                imageData = card.image,
                modifier = Modifier
                    .size(MaterialTheme.dimens.trackCoverSize)
                    .aspectRatio(1f)
                    .clip(MaterialTheme.shapes.extraSmall)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.name.ifEmpty { stringResource(R.string.withoutName) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val authors = card.artistNames().formatAuthors().ifEmpty {
                stringResource(if (card is ObjectData.Card.Anime) R.string.studioIsUnknown else R.string.withoutAuthor)
            }
            val duration = (card as? ObjectData.Card.Music)?.durationMs?.takeIf { it > 0 }
            Text(
                text = if (duration == null) authors else stringResource(
                    R.string.textWithDot,
                    authors,
                    formatPlayerTime(duration, withHours = duration >= HOUR_MS)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (extraActions.isNotEmpty()) {
            IconButton(onClick = ::openExtraOptions) {
                Icon(
                    imageVector = MoreVertIco,
                    modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                    tint = MaterialTheme.colorScheme.onBackground,
                    contentDescription = null
                )
            }
        }
    }
}

private const val HOUR_MS = 3_600_000L
