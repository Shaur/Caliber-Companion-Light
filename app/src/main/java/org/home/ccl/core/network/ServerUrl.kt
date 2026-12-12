package org.home.ccl.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object ServerUrl {
    fun normalize(raw: String): String {
        val input = raw.trim()
        require(input.isNotEmpty()) { "Введите адрес сервера" }
        val withScheme = if ("://" in input) input else "http://$input"
        val url = withScheme.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Некорректный адрес сервера")
        require(url.scheme == "http" || url.scheme == "https") {
            "Поддерживаются только адреса HTTP и HTTPS"
        }
        require(url.username.isEmpty() && url.password.isEmpty()) {
            "Логин и пароль указываются отдельно"
        }
        val path = url.encodedPath.trim('/')
        return url.newBuilder()
            .encodedPath(if (path.isEmpty()) "/" else "/$path/")
            .query(null)
            .fragment(null)
            .build()
            .toString()
    }

    fun resolve(baseUrl: String, value: String): String {
        val resolved = baseUrl.toHttpUrl().resolve(value)
            ?: throw IllegalArgumentException("Некорректная ссылка на ресурс")
        return resolved.toString()
    }

    fun hostKey(url: HttpUrl): String = url.host
}
