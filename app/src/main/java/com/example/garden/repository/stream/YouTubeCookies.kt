package com.example.garden.repository.stream

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.days

/** Эти cookie YouTube ставит только после входа в аккаунт */
private val LOGIN_COOKIES = setOf("SAPISID", "__Secure-3PAPISID")

private const val YOUTUBE_DOMAIN = ".youtube.com"

/** WebView не сообщает срок действия, а без него yt-dlp посчитал бы cookie просроченными */
private val LIFETIME = 365.days

/** "a=1; b=2" -> [(a, 1), (b, 2)]. Значение может само содержать "=". */
fun parseCookieHeader(header: String): List<Pair<String, String>> =
    header.split(';').mapNotNull { part ->
        val name = part.substringBefore('=').trim()
        if (name.isEmpty() || '=' !in part) null else name to part.substringAfter('=').trim()
    }

/** Формат cookies.txt, который понимает yt-dlp: поля разделены табуляцией. */
fun List<Pair<String, String>>.toNetscapeCookies(expiresAtSeconds: Long): String = buildString {
    append("# Netscape HTTP Cookie File\n")
    this@toNetscapeCookies.forEach { (name, value) ->
        append(listOf(YOUTUBE_DOMAIN, "TRUE", "/", "TRUE", expiresAtSeconds, name, value).joinToString("\t"))
        append('\n')
    }
}

/**
 * Вход в YouTube: с ним yt-dlp работает от имени аккаунта, и YouTube не просит доказать, что вы не бот.
 * Файл лежит во внутренней папке приложения и не попадает в резервную копию.
 */
class YouTubeCookies(private val context: Context) {
    private val file = File(context.noBackupFilesDir, "youtube_cookies.txt")

    private val _isSignedIn = MutableStateFlow(file.exists())
    val isSignedIn: StateFlow<Boolean> = _isSignedIn.asStateFlow()

    /** @return false, если пользователь ещё не вошёл */
    suspend fun save(cookieHeader: String): Boolean = withContext(Dispatchers.IO) {
        val cookies = parseCookieHeader(cookieHeader)
        if (cookies.none { (name, _) -> name in LOGIN_COOKIES }) return@withContext false
        val expiresAt = (System.currentTimeMillis() + LIFETIME.inWholeMilliseconds) / 1000
        file.writeText(cookies.toNetscapeCookies(expiresAt))
        _isSignedIn.value = true
        true
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
        _isSignedIn.value = false
    }

    /**
     * yt-dlp дописывает в файл обновлённые cookie, а процессов бывает два. Поэтому каждый получает свою копию,
     * и она заменяет общий файл, только если запуск удался.
     */
    suspend fun <T> withCopy(block: suspend (File?) -> T): T {
        val copy = withContext(Dispatchers.IO) {
            if (!file.exists()) null
            else file.copyTo(File(context.cacheDir, "yt-cookies-${UUID.randomUUID()}.txt"), overwrite = true)
        } ?: return block(null)

        try {
            val result = block(copy)
            // пока yt-dlp работал, пользователь мог выйти из аккаунта
            if (_isSignedIn.value && copy.length() > 0L) copy.copyTo(file, overwrite = true)
            return result
        } finally {
            copy.delete()
        }
    }
}
