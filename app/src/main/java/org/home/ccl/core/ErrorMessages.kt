package org.home.ccl.core

import java.io.IOException
import org.home.ccl.R
import retrofit2.HttpException

fun Throwable.toUserMessage(): UiText = when (this) {
    is LocalizedException -> UiText(messageRes, args)
    is LocalizedInputException -> UiText(messageRes)
    is HttpException -> when (code()) {
        400 -> UiText(R.string.error_http_400)
        401 -> UiText(R.string.error_http_401)
        403 -> UiText(R.string.error_http_403)
        404 -> UiText(R.string.error_http_404)
        429 -> UiText(R.string.error_http_429)
        in 500..599 -> UiText(R.string.error_http_server, listOf(code()))
        else -> UiText(R.string.error_http_other, listOf(code()))
    }
    is IOException -> UiText(R.string.common_network_error)
    is IllegalArgumentException -> UiText(R.string.common_invalid_data)
    else -> UiText(R.string.common_unknown_error)
}
