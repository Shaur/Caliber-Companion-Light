package org.home.ccl.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.home.ccl.R
import org.home.ccl.core.LocalizedInputException

object ServerUrl {
    fun normalize(raw: String): String {
        val input = raw.trim()
        if (input.isEmpty()) throw LocalizedInputException(R.string.error_server_url_required)
        val withScheme = if ("://" in input) input else "http://$input"
        val url = withScheme.toHttpUrlOrNull()
            ?: throw LocalizedInputException(R.string.error_server_url_invalid)
        if (url.scheme != "http" && url.scheme != "https") {
            throw LocalizedInputException(R.string.error_server_url_scheme)
        }
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            throw LocalizedInputException(R.string.error_server_url_credentials)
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
            ?: throw LocalizedInputException(R.string.error_resource_url_invalid)
        return resolved.toString()
    }

    fun hostKey(url: HttpUrl): String = url.host
}
