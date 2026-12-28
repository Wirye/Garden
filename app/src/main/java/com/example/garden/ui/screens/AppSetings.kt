package com.example.garden.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.Layer
import com.example.garden.R
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.SavedIcons
import com.example.garden.ui.components.AppAsyncImage
import com.example.garden.ui.components.CloseButton
import com.example.garden.ui.components.DialogWithChoice
import com.example.garden.ui.components.ListenBrainzTokenSettings
import com.example.garden.ui.components.LyricsPrioritySettings
import com.example.garden.ui.components.SettingsBlock
import com.example.garden.ui.components.YouTubeLoginSettings
import com.example.garden.ui.components.YtDlpSettings
import com.example.garden.ui.components.icons.LoginIco
import com.example.garden.ui.components.icons.LogoutIco
import com.example.garden.ui.components.icons.SearchIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.blockGestures
import com.example.garden.ui.utils.clearFocus
import com.example.garden.utils.search.searchInList
import com.example.garden.viewmodel.AuthViewModel
import com.example.garden.viewmodel.LayersViewModel
import com.example.garden.viewmodel.MusicSettingsViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@OptIn(FlowPreview::class)
@Composable
fun AppSettings(
    authViewModel: AuthViewModel,
    musicSettingsViewModel: MusicSettingsViewModel,
    layersViewModel: LayersViewModel,
    onClose: () -> Unit
) {
    val uiState by authViewModel.uiState.collectAsStateWithLifecycle()

    val focusManager = LocalFocusManager.current

    val haptic = LocalHapticFeedback.current

    val density = LocalDensity.current
    val topInsetPx = WindowInsets.safeDrawing.getTop(density)
    val rightInsetPx = WindowInsets.safeDrawing.getRight(density, LocalLayoutDirection.current)
    val leftInsetPx = WindowInsets.safeDrawing.getLeft(density, LocalLayoutDirection.current)

    val topInset = with(density) { topInsetPx.toDp() }
    val rightInset = with(density) { rightInsetPx.toDp() }
    val leftInset = with(density) { leftInsetPx.toDp() }

    val isAniLibertyAuthorized = uiState.isAniLibriaAuthorized
    val aniLibertyUserName = uiState.aniLibriaNickName
    val linkToAniLibertyAvatar = uiState.aniLibriaAvatarUrl

    val searchState = rememberTextFieldState(initialText = "")

    LaunchedEffect(Unit, isAniLibertyAuthorized) {
        if (isAniLibertyAuthorized) {
            authViewModel.refreshAniLibertyUserProfile()
        }
    }

    val settings = listOf(
        stringResource(R.string.AniLibriaAccount),
        stringResource(R.string.settingsLyricsPriority),
        stringResource(R.string.settingsListenBrainzToken),
        stringResource(R.string.settingsYtDlp),
        stringResource(R.string.settingsYouTubeLogin),
        stringResource(R.string.AboutApp)
    )

    val searchedSettings by remember(settings) {
        snapshotFlow { searchState.text.toString() }
            .debounce(500.milliseconds)
            .distinctUntilChanged()
            .map { query ->
                searchInList(settings, query, 30).ifEmpty { settings }
            }
    }.collectAsStateWithLifecycle(initialValue = settings)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .blockGestures()
            .clearFocus(focusManager)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(
                    top = topInset + MaterialTheme.spacing.screenHorizontal,
                    start = leftInset + MaterialTheme.spacing.screenHorizontal,
                    end = rightInset + MaterialTheme.spacing.screenHorizontal
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
            ) {
                CloseButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        focusManager.clearFocus()
                        onClose()
                    }
                )

                OutlinedTextField(
                    state = searchState,
                    modifier = Modifier
                        .weight(1f, fill = true)
                        .fillMaxWidth(),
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
                    lineLimits = TextFieldLineLimits.SingleLine
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f, fill = true),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(
                    searchedSettings.size,
                    key = { index -> searchedSettings[index] },
                    contentType = { "settings" }
                ) { index ->
                    when (searchedSettings[index]) {
                        stringResource(R.string.AniLibriaAccount) -> {
                            SettingsBlock {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .clickable {
                                                if (!isAniLibertyAuthorized) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                    layersViewModel.openLayer(
                                                        Layer.AniLibertyLoginPage()
                                                    )
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(MaterialTheme.spacing.medium),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
                                            ) {
                                                AppAsyncImage(
                                                    imageData = ImageData.Url("https://www.google.com/s2/favicons?domain=aniliberty.top&sz=128"),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(MaterialTheme.dimens.minButtonHeight)
                                                        .clip(CircleShape)
                                                )

                                                Text(
                                                    text = stringResource(R.string.Account),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            if (!isAniLibertyAuthorized) {
                                                Icon(
                                                    imageVector = LoginIco,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                        alpha = 0.3f
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    val aniLibertyProfileVisibleState =
                                        remember { MutableTransitionState(isAniLibertyAuthorized) }.apply {
                                            targetState = isAniLibertyAuthorized
                                        }

                                    AnimatedVisibility(
                                        visibleState = aniLibertyProfileVisibleState,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        var isLogoutAskExpanded by remember { mutableStateOf(false) }
                                        if (isLogoutAskExpanded) {
                                            DialogWithChoice(
                                                title = stringResource(R.string.LogoutFromAniLibria),
                                                message = stringResource(R.string.PersonalizedContentWillBecomeUnavailable),
                                                confirmButtonTitle = stringResource(R.string.Logout),
                                                dismissButtonTitle = stringResource(R.string.Cancel),
                                                onConfirm = {
                                                    isLogoutAskExpanded = false
                                                    authViewModel.logoutAniLiberty()
                                                },
                                                onDismiss = { isLogoutAskExpanded = false }
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(
                                                    MaterialTheme.shapes.extraLarge.copy(
                                                        topStart = CornerSize(0.dp),
                                                        topEnd = CornerSize(0.dp)
                                                    )
                                                )
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                    isLogoutAskExpanded = true
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(MaterialTheme.spacing.medium),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(
                                                        MaterialTheme.spacing.small
                                                    )
                                                ) {
                                                    AppAsyncImage(
                                                        imageData = if (linkToAniLibertyAvatar != null) ImageData.Url(
                                                            linkToAniLibertyAvatar
                                                        ) else null,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(MaterialTheme.dimens.minButtonHeight)
                                                            .clip(CircleShape)
                                                    )

                                                    Text(
                                                        text = aniLibertyUserName
                                                            ?: stringResource(R.string.withoutName),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }

                                                Icon(
                                                    imageVector = LogoutIco,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(MaterialTheme.dimens.iconLarge),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                        alpha = 0.3f
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        stringResource(R.string.settingsLyricsPriority) ->
                            LyricsPrioritySettings(musicSettingsViewModel)

                        stringResource(R.string.settingsListenBrainzToken) ->
                            ListenBrainzTokenSettings(musicSettingsViewModel)

                        stringResource(R.string.settingsYtDlp) -> YtDlpSettings(musicSettingsViewModel)

                        stringResource(R.string.settingsYouTubeLogin) -> YouTubeLoginSettings(
                            viewModel = musicSettingsViewModel,
                            onLogin = { layersViewModel.openLayer(Layer.YouTubeLoginPage()) }
                        )

                        stringResource(R.string.AboutApp) -> {
                            SettingsBlock {
                                Box(
                                    modifier = Modifier
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                            layersViewModel.openLayer(Layer.AboutAppPage())
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(MaterialTheme.spacing.medium),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
                                    ) {
                                        AppAsyncImage(
                                            imageData = ImageData.Resource(SavedIcons.INFO_ICO),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(MaterialTheme.dimens.minButtonHeight)
                                                .clip(CircleShape)
                                        )

                                        Text(
                                            text = stringResource(R.string.AboutApp),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(MaterialTheme.spacing.medium)
                    )
                }
            }
        }
    }
}
