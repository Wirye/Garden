package com.example.garden.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.LocalCustomColors
import com.example.garden.R
import com.example.garden.appsettings.LyricsPriority
import com.example.garden.ui.components.icons.DeleteIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.viewmodel.MusicSettingsViewModel

/** Какой текст песни искать первым: с таймкодами или обычный */
@Composable
fun LyricsPrioritySettings(viewModel: MusicSettingsViewModel) {
    val haptic = LocalHapticFeedback.current
    val priority by viewModel.lyricsPriority.collectAsStateWithLifecycle(initialValue = null)

    MusicSettingsColumn(title = stringResource(R.string.settingsLyricsPriority)) {
        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)) {
            LyricsPriority.entries.forEach { option ->
                FilterChip(
                    selected = priority == option,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        viewModel.setLyricsPriority(option)
                    },
                    label = {
                        Text(
                            text = stringResource(
                                when (option) {
                                    LyricsPriority.Synced -> R.string.lyricsSynced
                                    LyricsPriority.Plain -> R.string.lyricsPlain
                                }
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun ListenBrainzTokenSettings(viewModel: MusicSettingsViewModel) {
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val hasToken by viewModel.hasListenBrainzToken.collectAsStateWithLifecycle(initialValue = false)
    val tokenState = rememberTextFieldState()

    MusicSettingsColumn(
        title = stringResource(R.string.settingsListenBrainzToken),
        hint = stringResource(R.string.settingsListenBrainzTokenHint)
    ) {
        if (hasToken) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settingsListenBrainzTokenSaved),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        viewModel.saveListenBrainzToken("")
                    }
                ) {
                    Icon(
                        imageVector = DeleteIco,
                        contentDescription = stringResource(R.string.delete),
                        tint = LocalCustomColors.current.closeButton,
                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge)
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
            ) {
                OutlinedSecureTextField(
                    state = tokenState,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    contentPadding = PaddingValues(MaterialTheme.spacing.small)
                )

                Button(
                    enabled = tokenState.text.isNotBlank(),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        focusManager.clearFocus()
                        viewModel.saveListenBrainzToken(tokenState.text.toString())
                        tokenState.clearText()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.save),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun YtDlpSettings(viewModel: MusicSettingsViewModel) {
    val haptic = LocalHapticFeedback.current
    val state by viewModel.ytDlp.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.loadYtDlpVersion() }

    MusicSettingsColumn(
        title = stringResource(R.string.settingsYtDlp),
        hint = stringResource(R.string.settingsYtDlpHint)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                state.version?.let {
                    Text(
                        text = stringResource(R.string.settingsYtDlpVersion, it),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                state.resultId?.let {
                    Text(
                        text = stringResource(it, state.details),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                enabled = !state.isUpdating,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    viewModel.updateYtDlp()
                }
            ) {
                if (state.isUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                        strokeWidth = MaterialTheme.dimens.strokeThick
                    )
                } else {
                    Text(
                        text = stringResource(R.string.settingsYtDlpUpdate),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun YouTubeLoginSettings(viewModel: MusicSettingsViewModel, onLogin: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val isSignedIn by viewModel.isYouTubeSignedIn.collectAsStateWithLifecycle()

    MusicSettingsColumn(
        title = stringResource(R.string.settingsYouTubeLogin),
        hint = stringResource(R.string.settingsYouTubeLoginHint)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(if (isSignedIn) R.string.youTubeSignedIn else R.string.youTubeSignedOut),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    if (isSignedIn) viewModel.signOutOfYouTube() else onLogin()
                }
            ) {
                Text(
                    text = stringResource(if (isSignedIn) R.string.Logout else R.string.youTubeLogin),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun MusicSettingsColumn(
    title: String,
    hint: String? = null,
    content: @Composable () -> Unit
) {
    SettingsBlock {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaterialTheme.spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hint != null) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}
