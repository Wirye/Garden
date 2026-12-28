package com.example.garden.viewmodel

import android.webkit.CookieManager
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.garden.R
import com.example.garden.appsettings.AuthManager
import com.example.garden.appsettings.LyricsPriority
import com.example.garden.appsettings.SettingsManager
import com.example.garden.repository.stream.StreamException
import com.example.garden.repository.stream.StreamRepository
import com.example.garden.repository.stream.YouTubeCookies
import com.example.garden.utils.UserMessages
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class YtDlpState(
    val version: String? = null,
    val isUpdating: Boolean = false,
    /** Чем закончилось обновление */
    @StringRes val resultId: Int? = null,
    /** Подробности ошибки, подставляются в строку [resultId] */
    val details: String = ""
)

class MusicSettingsViewModel(
    private val settingsManager: SettingsManager,
    private val authManager: AuthManager,
    private val streamRepository: StreamRepository,
    private val youTubeCookies: YouTubeCookies,
    private val messages: UserMessages
) : ViewModel() {

    val lyricsPriority: Flow<LyricsPriority> = settingsManager.lyricsPriority

    val hasListenBrainzToken: Flow<Boolean> = authManager.hasListenBrainzToken

    val isYouTubeSignedIn: StateFlow<Boolean> = youTubeCookies.isSignedIn

    private val _ytDlp = MutableStateFlow(YtDlpState())
    val ytDlp: StateFlow<YtDlpState> = _ytDlp.asStateFlow()

    fun setLyricsPriority(priority: LyricsPriority) {
        viewModelScope.launch { settingsManager.setLyricsPriority(priority) }
    }

    /** Пустая строка удаляет токен */
    fun saveListenBrainzToken(token: String) {
        viewModelScope.launch {
            authManager.saveListenBrainzToken(token)
            messages.resetTokenMessage()
        }
    }

    /** @param cookieHeader cookie YouTube из WebView */
    fun saveYouTubeLogin(cookieHeader: String, onSaved: () -> Unit) {
        viewModelScope.launch {
            if (youTubeCookies.save(cookieHeader)) {
                messages.show(R.string.youTubeLoginSaved)
                onSaved()
            } else {
                messages.show(R.string.youTubeLoginNotFinished)
            }
        }
    }

    fun signOutOfYouTube() {
        CookieManager.getInstance().removeAllCookies(null)
        viewModelScope.launch { youTubeCookies.clear() }
    }

    fun loadYtDlpVersion() {
        viewModelScope.launch {
            val version = streamRepository.getYtDlpVersion()
            _ytDlp.update { it.copy(version = version) }
        }
    }

    fun updateYtDlp() {
        if (_ytDlp.value.isUpdating) return
        _ytDlp.update { it.copy(isUpdating = true, resultId = null, details = "") }
        viewModelScope.launch {
            val result = streamRepository.updateYtDlp()
            val error = result.exceptionOrNull()
            val resultId = result.fold(
                onSuccess = { isUpdated ->
                    if (isUpdated) R.string.settingsYtDlpUpdated else R.string.settingsYtDlpLatest
                },
                onFailure = {
                    when (it) {
                        is StreamException.Engine -> R.string.settingsYtDlpErrorEngine
                        is UnknownHostException, is ConnectException, is SocketTimeoutException, is SSLException ->
                            R.string.settingsYtDlpError

                        else -> R.string.settingsYtDlpErrorOther
                    }
                }
            )
            val version = streamRepository.getYtDlpVersion()
            _ytDlp.update {
                it.copy(
                    version = version,
                    isUpdating = false,
                    resultId = resultId,
                    details = error?.let { e -> e.message ?: e.javaClass.simpleName }.orEmpty()
                )
            }
        }
    }
}
