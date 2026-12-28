package com.example.garden.repository.music

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.observer.ResponseObserver
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import kotlin.time.TimeSource

/** Писать ли в Logcat запросы и ответы MusicBrainz, ListenBrainz и Deezer */
const val LOG_HTTP = true

/** Сколько символов ответа писать: поиск отдаёт сотни килобайт */
private const val MAX_BODY_CHARS = 6_000

/** Длиннее Logcat обрезает строку сам */
private const val LOG_LINE_CHARS = 3_500

/**
 * HTTP-клиент, который пишет в Logcat каждый запрос, код ответа, время и начало тела.
 * Заголовки не пишутся: в них токен ListenBrainz.
 *
 * @param tag по нему записи ищутся в Logcat
 */
fun createLoggingHttpClient(tag: String): HttpClient? {
    if (!LOG_HTTP) return null

    val requestLogger = createClientPlugin("RequestLogger") {
        on(Send) { request: HttpRequestBuilder ->
            val name = "${request.method.value} ${request.url.buildString()}"
            Log.d(tag, "→ $name")
            val start = TimeSource.Monotonic.markNow()
            try {
                proceed(request).also { call ->
                    Log.d(tag, "← ${call.response.status.value} за ${start.elapsedNow()} $name")
                }
            } catch (e: Throwable) {
                Log.w(tag, "✕ ${e.javaClass.simpleName}: ${e.message} за ${start.elapsedNow()} $name")
                throw e
            }
        }
    }

    return HttpClient {
        install(requestLogger)
        install(ResponseObserver) {
            onResponse { response ->
                val body = response.bodyAsText()
                val shown = body.take(MAX_BODY_CHARS)
                val rest = body.length - shown.length
                shown.chunked(LOG_LINE_CHARS).forEach { Log.v(tag, it) }
                Log.v(tag, "тело ${body.length} симв.${if (rest > 0) ", скрыто $rest" else ""}: ${response.request.url}")
            }
        }
    }
}
