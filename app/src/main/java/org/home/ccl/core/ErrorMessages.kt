package org.home.ccl.core

import java.io.IOException
import retrofit2.HttpException

fun Throwable.toUserMessage(): String = when (this) {
    is HttpException -> when (code()) {
        400 -> "Сервер отклонил запрос. Проверьте адрес и данные"
        401 -> "Неверный логин или пароль"
        403 -> "Действие запрещено настройками сервера"
        404 -> "Ресурс не найден на сервере"
        429 -> "Слишком много попыток. Попробуйте позже"
        in 500..599 -> "Ошибка сервера (${code()})"
        else -> "Ошибка HTTP ${code()}"
    }
    is IOException -> message?.takeIf { it.isNotBlank() }
        ?: "Не удалось подключиться к серверу"
    is IllegalArgumentException -> message?.takeIf { it.isNotBlank() }
        ?: "Некорректные данные"
    else -> message?.takeIf { it.isNotBlank() } ?: "Неизвестная ошибка"
}
