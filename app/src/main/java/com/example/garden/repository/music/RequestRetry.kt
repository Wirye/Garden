package com.example.garden.repository.music

import android.util.Log
import com.github.wirye.listenBrainzkt.exception.ListenBrainzException
import com.github.wirye.musicBrainzkt.exception.MusicBrainzException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val MAX_ATTEMPTS = 3

/** Время на одну попытку. Сюда входит и очередь библиотеки: она отправляет не больше запроса в 1-1,5 секунды */
private val ATTEMPT_TIMEOUT = 15.seconds

/**
 * Повторяет запрос, если сбой временный: нет связи, таймаут, перегрузка сервера.
 * Успешный ответ, в том числе пустой, и ошибка в самом запросе не повторяются.
 *
 * @param tag по нему записи ищутся в Logcat
 */
class RequestRetry(private val tag: String) {
    /** Пауза после перегрузки общая для всех запросов к сервису */
    @Volatile
    private var resumeAt = TimeSource.Monotonic.markNow()

    suspend fun <T> run(name: String, request: suspend () -> Result<T>): Result<T> {
        var lastError: Exception = IOException("Запрос не отправлен")
        for (attempt in 1..MAX_ATTEMPTS) {
            // пока ждём, другой запрос может продлить паузу
            while (resumeAt.hasNotPassedNow()) delay(-resumeAt.elapsedNow())

            val error = try {
                // getOrThrow внутри таймаута возвращает и отмену, которую библиотека прячет в Result
                return Result.success(withTimeout(ATTEMPT_TIMEOUT) { request().getOrThrow() })
            } catch (e: Exception) {
                // отменили нас самих: выходим. Таймаут и отмена изнутри HTTP-клиента это обычный сбой
                currentCoroutineContext().ensureActive()
                e
            }
            lastError = error

            val status = error.httpStatus()
            val isTransient = when (status) {
                408, 429, 500, 502, 503, 504 -> true
                null -> error is IOException || error is CancellationException
                else -> false
            }
            Log.w(tag, "$name: попытка $attempt/$MAX_ATTEMPTS, временный сбой=$isTransient, ${error.javaClass.simpleName}: ${error.message}")

            if (!isTransient) break
            if (status == 429 || status == 503) {
                // при превышении частоты сервер отклоняет все запросы, поэтому ждут все
                pauseAll((error as? ListenBrainzException.RateLimitException)?.resetInSeconds?.seconds ?: (2 * attempt).seconds)
            } else if (attempt < MAX_ATTEMPTS) {
                delay(attempt.seconds)
            }
        }
        return Result.failure(lastError)
    }

    private fun pauseAll(pause: Duration) {
        val until = TimeSource.Monotonic.markNow() + pause
        if (until > resumeAt) resumeAt = until
    }

    private fun Exception.httpStatus(): Int? = when (this) {
        is ListenBrainzException.RateLimitException -> 429
        is ListenBrainzException.ServerErrorException -> code
        // в musicBrainz-kt код есть только в тексте исключения
        is MusicBrainzException.ServerErrorException -> STATUS.find(message.orEmpty())?.value?.toIntOrNull()
        is ListenBrainzException, is MusicBrainzException -> 400
        else -> null
    }

    private companion object {
        val STATUS = Regex("""\b[45]\d{2}\b""")
    }
}
