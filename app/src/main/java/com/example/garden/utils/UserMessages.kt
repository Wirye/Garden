package com.example.garden.utils

import androidx.annotation.StringRes
import com.example.garden.R
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicBoolean

/** Сообщения из слоёв, которые не знают про экран: репозиториев и сервиса. Показывает их MainScreen. */
class UserMessages {
    private val _messages = MutableSharedFlow<Int>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val messages = _messages.asSharedFlow()

    private val tokenMessageShown = AtomicBoolean(false)

    fun show(@StringRes message: Int) {
        _messages.tryEmit(message)
    }

    /** Один раз за запуск: иначе сообщение появлялось бы на каждой странице артиста. */
    fun listenBrainzTokenNeeded() {
        if (tokenMessageShown.compareAndSet(false, true)) show(R.string.listenBrainzTokenNeeded)
    }

    /** Токен поменяли: если он снова не подойдёт, об этом нужно сказать ещё раз. */
    fun resetTokenMessage() = tokenMessageShown.set(false)
}
