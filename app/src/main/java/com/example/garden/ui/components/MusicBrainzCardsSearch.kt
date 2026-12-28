package com.example.garden.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.R
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.ObjectData
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.bottomSheetAnimateAndDismiss
import com.example.garden.viewmodel.ListSearchState
import com.example.garden.viewmodel.SearchViewModel
import kotlinx.coroutines.launch

/** Поиск карточки MusicBrainz для ручного связывания: трека, альбома или артиста. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicBrainzCardsSearch(
    elementType: ElementType,
    initCard: ObjectData.Card? = null,
    searchViewModel: SearchViewModel,
    onSave: (ObjectData.Card) -> Unit,
    onDismiss: () -> Unit
) {
    val searchState = rememberTextFieldState()

    val searchResults = remember(searchViewModel, elementType) {
        searchViewModel.linkingMusicBrainzSearchFlow(elementType)
    }.collectAsStateWithLifecycle(ListSearchState.Loading).value

    LaunchedEffect(searchState.text) {
        if (searchState.text.length >= 3) {
            searchViewModel.linkingSearch(searchState.text.toString().trim())
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()

    val animateAndDismiss = {
        bottomSheetAnimateAndDismiss(coroutineScope, sheetState, onDismiss)
        searchViewModel.clearLinkingSearch()
    }

    var selectedCard by remember { mutableStateOf(initCard) }

    ModalBottomSheet(
        onDismissRequest = {
            onDismiss()
            searchViewModel.clearLinkingSearch()
        },
        sheetState = sheetState
    ) {
        val haptic = LocalHapticFeedback.current
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val coroutineScope = rememberCoroutineScope()
        var isLoading by remember { mutableStateOf(false) }

        val saveCard = {
            coroutineScope.launch {
                val selectedCard = selectedCard ?: return@launch
                isLoading = true

                val card = searchViewModel.getMusicBrainzCard(selectedCard)
                isLoading = false
                animateAndDismiss()
                onSave(card)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .blockGestures()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = stringResource(R.string.SelectCard_action),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    state = searchState,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.Search),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = SearchIco,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
                        )
                    },
                    onKeyboardAction = { _ ->
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    lineLimits = TextFieldLineLimits.SingleLine
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(bottom = MaterialTheme.dimens.minButtonHeight + MaterialTheme.spacing.medium)
                    ) {
                        when (searchResults) {
                            is ListSearchState.Success -> {
                                items(
                                    count = (searchResults.items.size),
                                    key = { it.toString() },
                                    contentType = { "MusicBrainzCardSearchItem" }
                                ) { index ->
                                    val entity =
                                        searchResults.items[index]

                                    val card = entity.info as? ObjectData.Card

                                    if (card?.externalId != null) {
                                        val isSelected =
                                            card.externalId == selectedCard?.externalId

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MaterialTheme.shapes.medium)
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                                    selectedCard = card
                                                }
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                                )
                                        ) {
                                            CardPreview(isSupportDragging = false, card = card)
                                        }
                                    }
                                }
                            }

                            is ListSearchState.Loading -> {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                MaterialTheme.colorScheme.secondaryContainer.copy(
                                                    alpha = 0.5f
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ShapesLoadingIndicator()
                                    }
                                }
                            }

                            is ListSearchState.Empty, is ListSearchState.Idle -> {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.nothingIsHere),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.38f
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(horizontal = MaterialTheme.spacing.screenHorizontal)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = selectedCard != null && !isLoading,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            selectedCard?.let { saveCard() }
                        },
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(MaterialTheme.dimens.iconMedium),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = MaterialTheme.dimens.strokeThick
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.apply),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
