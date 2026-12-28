package com.example.garden.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.example.garden.R
import com.example.garden.ui.components.icons.DownloadIco2
import com.example.garden.ui.components.icons.MoreVertIco
import com.example.garden.ui.screens.LocalHazeLayers
import com.example.garden.ui.theme.dimens

/** Три точки у серии и главы. Если скачивать нечего, например файл уже на устройстве, кнопки нет. */
@Composable
fun DownloadMenu(
    isAvailable: Boolean,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onBackground
) {
    if (!isAvailable) return

    val haptic = LocalHapticFeedback.current
    var isExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                isExpanded = true
            }
        ) {
            Icon(
                imageVector = MoreVertIco,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
            )
        }

        DropDownMenuWithBlur(
            expanded = { isExpanded },
            onDismissRequest = { isExpanded = false },
            hazeState = LocalHazeLayers.current.mainScreen
        ) {
            PopupMenuItem(
                text = stringResource(R.string.download),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    isExpanded = false
                    onDownload()
                }
            ) {
                Icon(
                    imageVector = DownloadIco2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                )
            }
        }
    }
}
