package com.example.garden.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.example.garden.LocalCustomColors
import com.example.garden.R
import com.example.garden.ui.components.icons.PlayArrowFilledIco
import com.example.garden.ui.components.icons.RadioIco
import com.example.garden.ui.components.icons.StarIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing

/**
 * Кнопки под названием на страницах артиста, альбома и плейлиста.
 *
 * @param favourite null, если карточка не сохранена: избранное есть только у сохранённых
 * @param onRadio null, если радио на странице нет
 */
@Composable
fun PlayAndFavouriteButtons(
    modifier: Modifier = Modifier,
    isPlayEnabled: Boolean,
    favourite: Boolean?,
    onPlay: () -> Unit,
    onFavourite: () -> Unit,
    onRadio: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onPlay()
            },
            enabled = isPlayEnabled,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(
                containerColor = LocalCustomColors.current.closeButton,
                contentColor = LocalCustomColors.current.onCloseButton
            )
        ) {
            Icon(
                imageVector = PlayArrowFilledIco,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Text(
                text = stringResource(R.string.play),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing)
            )
        }

        if (onRadio != null) {
            TonalIconButton(
                icon = RadioIco,
                contentDescription = stringResource(R.string.radio),
                isActive = false,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onRadio()
                }
            )
        }

        if (favourite != null) {
            TonalIconButton(
                icon = StarIco,
                contentDescription = stringResource(R.string.collectionFavourites),
                isActive = favourite,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onFavourite()
                }
            )
        }
    }
}

@Composable
private fun TonalIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors().copy(
            containerColor = if (isActive) LocalCustomColors.current.closeButton
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
            contentColor = if (isActive) LocalCustomColors.current.onCloseButton
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Icon(
            modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
            imageVector = icon,
            contentDescription = contentDescription
        )
    }
}
