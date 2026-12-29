package com.example.garden.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.example.garden.R
import com.example.garden.ui.theme.spacing
import com.example.garden.ui.utils.bottomSheetAnimateAndDismiss
import com.example.garden.utils.youTubeVideoId

private fun searchUrl(query: String): String =
    Uri.Builder().scheme("https").authority("music.youtube.com").path("search")
        .appendQueryParameter("q", query)
        .build().toString()

/**
 * YouTube Music внутри приложения: пользователь сам находит трек, у которого нет ссылки, или меняет неверную.
 *
 * @param query что искать сразу: «исполнитель название»
 * @param onPick id видео, открытого в момент нажатия «Готово»
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubePickerBottomSheet(
    query: String,
    onPick: (videoId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var canGoBack by remember { mutableStateOf(false) }
    var videoId by remember { mutableStateOf<String?>(null) }

    val webView = remember(context) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                /** Вызывается и при переходах внутри страницы, когда она сама не перезагружается */
                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    canGoBack = view.canGoBack()
                    videoId = url?.youTubeVideoId()
                }

                /** Ссылки вида intent:// открыли бы приложение YouTube */
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    request.url.scheme != "https"
            }
            loadUrl(searchUrl(query))
        }
    }
    DisposableEffect(webView) {
        onDispose { webView.destroy() }
    }

    fun close() = bottomSheetAnimateAndDismiss(
        coroutineScope = coroutineScope,
        sheetState = sheetState,
        onDismiss = onDismiss
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // жесты нужны самой странице: иначе прокрутка вверх закрывала бы шторку
        sheetGesturesEnabled = false,
        dragHandle = null,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        BackHandler { if (canGoBack) webView.goBack() else close() }

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(MaterialTheme.spacing.screenHorizontal),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)
            ) {
                CloseButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        close()
                    }
                )
                Text(
                    text = stringResource(R.string.youTubePickerHint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = videoId != null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        videoId?.let(onPick)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.youTubeLoginDone),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            AndroidView(factory = { webView }, modifier = Modifier.fillMaxWidth().weight(1f))
        }
    }
}
