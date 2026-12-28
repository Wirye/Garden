package com.example.garden.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.example.garden.R
import com.example.garden.ui.components.icons.AddIco
import com.example.garden.ui.components.icons.DownloadIco2
import com.example.garden.ui.components.icons.EditIco
import com.example.garden.ui.components.icons.MoreVertIco
import com.example.garden.ui.components.icons.SaveIco
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.components.icons.SettingsIco
import com.example.garden.ui.screens.LocalHazeLayers
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import kotlin.math.abs

@Composable
fun MainPageTopBar(
    modifier: Modifier = Modifier,
    isSupportCreatingAndEditing: Boolean = true,
    offsetPx: () -> Float,
    isStrokeVisible: Boolean = true,
    active: Boolean = true,
    heightState: (Dp) -> Unit = {},
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    /** null, если ничего не скачивается: тогда кнопки нет */
    onDownloads: (() -> Unit)? = null,
    onAddCarousel: () -> Unit,
    onSavedPage: () -> Unit,
    onEdit: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val strokeWidth = with(LocalDensity.current) { MaterialTheme.dimens.strokeExtraThin.toPx() }

    val strokeAlpha by animateFloatAsState(
        targetValue = if (isStrokeVisible) 0.3f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "stroke alpha"
    )

    val density = LocalDensity.current
    val topInsetPx = WindowInsets.safeDrawing.getTop(density)
    val rightInsetPx = WindowInsets.safeDrawing.getRight(density, LocalLayoutDirection.current)
    val leftInsetPx = WindowInsets.safeDrawing.getLeft(density, LocalLayoutDirection.current)

    val topInset = with(density) { topInsetPx.toDp() }
    val rightInset = with(density) { rightInsetPx.toDp() }
    val leftInset = with(density) { leftInsetPx.toDp() }

    Box(
        modifier = modifier.onGloballyPositioned {
            heightState(with(density) { it.size.height.toDp() })
        }
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = topInset, start = leftInset, end = rightInset)
                .graphicsLayer {
                    translationY = if (active) offsetPx() else -size.height
                    alpha = if (!active) 0f else 1f
                }
                .background(Color.Transparent)
                .drawBehind {
                    val y = size.height - strokeWidth / 2

                    drawLine(
                        color = Color.White,
                        alpha = strokeAlpha,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = strokeWidth
                    )
                }
        ) {
            val additionPadding = MaterialTheme.spacing.extraLarge
            val screenHorizontal = MaterialTheme.spacing.screenHorizontal
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = additionPadding, horizontal = screenHorizontal)
                    .graphicsLayer {
                        this.alpha = (1f - abs(offsetPx()) / abs(size.height * 2))
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Row {
                    IconButton(
                        enabled = active,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onSearch()
                        },
                    ) {
                        Icon(
                            imageVector = SearchIco,
                            modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = null
                        )
                    }
                    if (onDownloads != null) {
                        IconButton(
                            enabled = active,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onDownloads()
                            },
                        ) {
                            Icon(
                                imageVector = DownloadIco2,
                                modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                tint = MaterialTheme.colorScheme.onBackground,
                                contentDescription = stringResource(R.string.downloadsTitle)
                            )
                        }
                    }
                    IconButton(
                        enabled = active,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onSettings()
                        },
                    ) {
                        Icon(
                            imageVector = SettingsIco,
                            modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                            tint = MaterialTheme.colorScheme.onBackground,
                            contentDescription = null
                        )
                    }
                    val isExpanded = remember { mutableStateOf(false) }
                    Box {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                isExpanded.value = !isExpanded.value
                            },
                        ) {
                            Icon(
                                imageVector = MoreVertIco,
                                modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                tint = MaterialTheme.colorScheme.onBackground,
                                contentDescription = null
                            )
                        }

                        DropDownMenuWithBlur(
                            expanded = { isExpanded.value },
                            hazeState = LocalHazeLayers.current.mainScreen,
                            onDismissRequest = { isExpanded.value = false }
                        ) {
                            if (isSupportCreatingAndEditing) {
                                PopupMenuItem(
                                    text = stringResource(R.string.edit),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        onEdit()
                                        isExpanded.value = false
                                    }
                                ) {
                                    Icon(
                                        imageVector = EditIco,
                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        contentDescription = null
                                    )
                                }

                                PopupMenuItem(
                                    text = stringResource(R.string.Saved),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        onSavedPage()
                                        isExpanded.value = false
                                    }
                                ) {
                                    Icon(
                                        imageVector = SaveIco,
                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        contentDescription = null
                                    )
                                }

                                PopupMenuItem(
                                    text = stringResource(R.string.addCarousel),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        onAddCarousel()
                                        isExpanded.value = false
                                    }
                                ) {
                                    Icon(
                                        imageVector = AddIco,
                                        modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        contentDescription = null
                                    )
                                }
                            } else {
                                PopupMenuItem(
                                    text = stringResource(R.string.nothingIsHere),
                                    textColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                                    onClick = {
                                        isExpanded.value = false
                                    }
                                ) {}
                            }
                        }
                    }
                }
            }
        }
    }
}

class SmartCollapsingTopBarState(
    val topBarHeightPx: Float,
    val minBarOffset: Float,
    private val listState: LazyListState
) {
    var barOffsetPx by mutableFloatStateOf(0f)
        private set

    var firstElementScrollOffset by mutableFloatStateOf(0f)
        private set

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            val deltaPx = consumed.y
            barOffsetPx = (barOffsetPx + deltaPx).coerceIn(-topBarHeightPx - minBarOffset, 0f)

            firstElementScrollOffset =
                if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else Int.MAX_VALUE.toFloat()

            return super.onPostScroll(consumed, available, source)
        }
    }

    fun resetBarOffset() {
        barOffsetPx = 0f
    }
}

@Composable
fun rememberSmartCollapsingTopBarState(
    topBarHeight: Dp,
    minBarOffset: Dp,
    listState: LazyListState
): SmartCollapsingTopBarState {
    val density = LocalDensity.current
    val topBarHeightPx = with(density) { topBarHeight.toPx() }
    val minBarOffset = with(density) { minBarOffset.toPx() }

    return remember(topBarHeightPx, listState, minBarOffset) {
        SmartCollapsingTopBarState(topBarHeightPx, minBarOffset, listState)
    }
}