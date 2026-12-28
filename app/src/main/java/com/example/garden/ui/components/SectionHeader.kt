package com.example.garden.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.garden.R
import com.example.garden.ui.components.icons.ChevronForwardText
import com.example.garden.ui.theme.dimens

/** Заголовок раздела с кнопкой «Смотреть все», как у каруселей на главных экранах. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onWatchAll: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        if (onWatchAll != null) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onWatchAll()
                }
            ) {
                Icon(
                    imageVector = ChevronForwardText,
                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                    tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f),
                    contentDescription = stringResource(R.string.watchAll)
                )
            }
        }
    }
}
