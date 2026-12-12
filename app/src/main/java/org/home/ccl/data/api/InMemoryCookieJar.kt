package org.home.ccl.data.api

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, List<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isNotEmpty()) {
            store[url.host] = cookies
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val valid = store[url.host].orEmpty().filter { it.expiresAt > now }
        store[url.host] = valid
        return valid
    }

    fun hasCookies(url: HttpUrl): Boolean = loadForRequest(url).isNotEmpty()

    fun clear() = store.clear()
}
