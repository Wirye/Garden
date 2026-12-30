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
import com.example.garden.ui.components.icons.MoreVertIco
import com.example.garden.ui.screens.LocalHazeLayers
import com.example.garden.ui.theme.dimens

/** Кнопка «ещё» в правом верхнем углу страницы карточки и плеера. Без действий не показывается. */
@Composable
fun PageActionsMenu(
    actions: List<CardExtraAction>,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onBackground
) {
    if (actions.isEmpty()) return

    val haptic = LocalHapticFeedback.current
    var isExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                isExpanded = !isExpanded
            }
        ) {
            Icon(
                imageVector = MoreVertIco,
                modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                tint = tint,
                contentDescription = null
            )
        }

        DropDownMenuWithBlur(
            expanded = { isExpanded },
            onDismissRequest = { isExpanded = false },
            hazeState = LocalHazeLayers.current.mainScreen
        ) {
            actions.forEach { action ->
                PopupMenuItem(
                    text = stringResource(action.titleId),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        action.onClick()
                        isExpanded = false
                    }
                ) {
                    Icon(
                        imageVector = action.icon,
                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                        tint = MaterialTheme.colorScheme.onBackground,
                        contentDescription = null
                    )
                }
            }
        }
    }
}
