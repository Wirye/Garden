package com.example.garden.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.musicplayer.parseArtistRef
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.LyricsSearchBottomSheet
import com.example.garden.ui.components.icons.ContentPasteIco
import com.example.garden.ui.components.icons.SaveIco
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.clearFocus
import com.example.garden.utils.rememberMediaDuration
import kotlinx.coroutines.launch

@Composable
fun LyricsEditorPage(
    layer: Layer.LyricsEditor,
    closeLayer: () -> Unit,
    closeAndApply: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current

    val density = LocalDensity.current
    val topInsetPx = WindowInsets.safeDrawing.getTop(density)
    val rightInsetPx = WindowInsets.safeDrawing.getRight(density, LocalLayoutDirection.current)
    val leftInsetPx = WindowInsets.safeDrawing.getLeft(density, LocalLayoutDirection.current)
    val bottomInsetPx = WindowInsets.safeDrawing.getBottom(density)

    val topInset = with(density) { topInsetPx.toDp() }
    val rightInset = with(density) { rightInsetPx.toDp() }
    val leftInset = with(density) { leftInsetPx.toDp() }
    val bottomInset = with(density) { bottomInsetPx.toDp() }

    val lyricsState = rememberTextFieldState(initialText = layer.lyrics ?: "")
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var isSearchExpanded by remember { mutableStateOf(false) }
    val fileDurationSeconds by rememberMediaDuration(layer.fileUri) // секунды, 0 пока считается или файла нет

    if (isSearchExpanded) {
        LyricsSearchBottomSheet(
            trackName = layer.name,
            artist = layer.authors.firstOrNull()?.let { parseArtistRef(it).name },
            fileDurationSeconds = fileDurationSeconds,
            onPick = { text ->
                // заменяем весь текст; сохранить - обычной кнопкой «Сохранить»
                lyricsState.edit {
                    replace(0, length, text)
                    placeCursorBeforeCharAt(0)
                }
            },
            onDismiss = { isSearchExpanded = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .blockGestures()
            .clearFocus(focusManager)
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = topInset + MaterialTheme.spacing.screenHorizontal,
                    start = leftInset + MaterialTheme.spacing.screenHorizontal,
                    end = rightInset + MaterialTheme.spacing.screenHorizontal
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CloseButton {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                closeLayer()
            }

            Text(
                modifier = Modifier.weight(1f, fill = false),
                text = stringResource(R.string.lyricsEditor),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                softWrap = false
            )

            Spacer(modifier = Modifier.size(MaterialTheme.dimens.minButtonHeight))
        }

        OutlinedTextField(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(
                    start = leftInset + MaterialTheme.spacing.screenHorizontal,
                    end = rightInset + MaterialTheme.spacing.screenHorizontal
                ),
            state = lyricsState,
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            placeholder = {
                Text(
                    text = stringResource(R.string.lyrics),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            contentPadding = PaddingValues(MaterialTheme.spacing.small)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = leftInset + MaterialTheme.spacing.screenHorizontal,
                    end = rightInset + MaterialTheme.spacing.screenHorizontal,
                    bottom = bottomInset + MaterialTheme.spacing.screenHorizontal
                ),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                shape = CircleShape,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    scope.launch {
                        val pasted = clipboard.getClipEntry()?.clipData
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (!pasted.isNullOrEmpty()) {
                            lyricsState.edit {
                                val start = selection.min
                                replace(start, selection.max, pasted)
                                placeCursorBeforeCharAt(start + pasted.length)
                            }
                        }
                    }
                }
            ) {
                Icon(
                    modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                    imageVector = ContentPasteIco,
                    contentDescription = stringResource(R.string.paste)
                )
            }

            Button(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                shape = CircleShape,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    closeAndApply(lyricsState.text.toString())
                }
            ) {
                Text(
                    text = stringResource(R.string.Save),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Button(
                shape = CircleShape,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    isSearchExpanded = true
                }
            ) {
                Icon(
                    modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                    imageVector = SearchIco,
                    contentDescription = stringResource(R.string.search)
                )
            }
        }
    }
}