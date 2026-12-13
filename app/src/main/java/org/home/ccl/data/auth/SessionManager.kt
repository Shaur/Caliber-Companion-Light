package org.home.ccl.data.auth

import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.home.ccl.R
import org.home.ccl.core.LocalizedException
import org.home.ccl.core.LocalizedInputException
import org.home.ccl.core.network.ServerUrl
import org.home.ccl.core.security.CredentialStore
import org.home.ccl.data.api.CwngApi
import org.home.ccl.data.api.InMemoryCookieJar
import org.home.ccl.data.api.LoginRequestDto
import org.home.ccl.data.api.UserDto
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.domain.model.UserProfile
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class SessionManager(
    private val settingsStore: SettingsStore,
    private val credentialStore: CredentialStore,
    private val cookieJar: InMemoryCookieJar,
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    private val loginMutex = Mutex()
    private val _user = MutableStateFlow<UserProfile?>(null)
    val user: StateFlow<UserProfile?> = _user.asStateFlow()

    @Volatile
    private var activeServerUrl: String? = null

    @Volatile
    private var activeUsername: String? = null

    @Volatile
    private var activePassword: String? = null

    @Volatile
    private var cachedApi: CwngApi? = null

    suspend fun restoreSession(): UserProfile? {
        val account = settingsStore.account()
        val password = credentialStore.getPassword()
        if (account.serverUrl.isBlank() || account.username.isBlank() || password.isNullOrEmpty()) {
            return null
        }
        return login(account.serverUrl, account.username, password)
    }

    suspend fun login(serverUrl: String, username: String, password: String): UserProfile =
        loginMutex.withLock {
            val normalizedUrl = ServerUrl.normalize(serverUrl)
            val normalizedUsername = username.trim()
            if (normalizedUsername.isEmpty()) throw LocalizedInputException(R.string.error_username_required)
            if (password.isEmpty()) throw LocalizedInputException(R.string.error_password_required)

            if (activeServerUrl != normalizedUrl) {
                cookieJar.clear()
                activePassword = null
            }
            val api = apiFor(normalizedUrl)
            val csrf = api.getCsrf().csrfToken
            val response = api.login(
                csrfToken = csrf,
                request = LoginRequestDto(
                    username = normalizedUsername,
                    password = password,
                    remember = true,
                ),
            )
            if (!response.isSuccessful) throw HttpException(response)
            val profile = (response.body() ?: throw LocalizedException(R.string.error_empty_server_response)).toDomain()

            activeServerUrl = normalizedUrl
            activeUsername = normalizedUsername
            activePassword = password
            settingsStore.saveAccount(normalizedUrl, normalizedUsername)
            credentialStore.savePassword(password)
            _user.value = profile
            profile
        }

    suspend fun <T> withSession(
        block: suspend (api: CwngApi, serverUrl: String) -> T,
    ): T {
        val (api, serverUrl) = ensureAuthenticated()
        return try {
            block(api, serverUrl)
        } catch (error: HttpException) {
            if (error.code() != 401) throw error
            val account = settingsStore.account()
            val password = credentialStore.getPassword()
                ?: throw LocalizedException(R.string.error_session_expired)
            login(account.serverUrl, account.username, password)
            block(apiFor(account.serverUrl), account.serverUrl)
        }
    }

    suspend fun logout() {
        try {
            withSession { api, _ ->
                val csrf = api.getCsrf().csrfToken
                api.logout(csrf)
            }
        } catch (_: Exception) {
            // Local logout must succeed even when the server is unavailable.
        } finally {
            cookieJar.clear()
            activeServerUrl = null
            activeUsername = null
            activePassword = null
            cachedApi = null
            credentialStore.clear()
            settingsStore.clearAccount()
            _user.value = null
        }
    }

    suspend fun accountKey(): String {
        val account = settingsStore.account()
        val value = "${account.serverUrl}|${account.username.lowercase()}"
        return MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(ACCOUNT_KEY_LENGTH)
    }

    suspend fun <T> withKoSyncCredentials(
        block: suspend (serverUrl: String, username: String, password: String) -> T,
    ): T {
        val account = settingsStore.account()
        val password = credentialStore.getPassword()
        if (account.serverUrl.isBlank() || account.username.isBlank() || password.isNullOrEmpty()) {
            throw LocalizedException(R.string.error_kosync_login_required)
        }
        return block(ServerUrl.normalize(account.serverUrl), account.username.trim(), password)
    }

    private suspend fun ensureAuthenticated(): Pair<CwngApi, String> {
        val account = settingsStore.account()
        if (account.serverUrl.isBlank() || account.username.isBlank()) {
            throw LocalizedException(R.string.error_server_not_configured)
        }
        val serverUrl = ServerUrl.normalize(account.serverUrl)
        val password = credentialStore.getPassword()
        val needsLogin = activeServerUrl != serverUrl ||
            activeUsername != account.username ||
            activePassword == null ||
            password == null ||
            !cookieJar.hasCookies(serverUrl.toHttpUrl())
        if (needsLogin) {
            if (password == null) throw LocalizedException(R.string.error_login_required)
            login(serverUrl, account.username, password)
        }
        return apiFor(serverUrl) to serverUrl
    }

    @Synchronized
    private fun apiFor(serverUrl: String): CwngApi {
        val current = cachedApi
        if (current != null && activeServerUrl == serverUrl) return current
        return Retrofit.Builder()
            .baseUrl(serverUrl)
            .client(httpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(CwngApi::class.java)
            .also {
                activeServerUrl = serverUrl
                cachedApi = it
            }
    }

    private companion object {
        const val ACCOUNT_KEY_LENGTH = 24
    }
}

private fun UserDto.toDomain() = UserProfile(
    id = id,
    name = name,
    instanceName = instanceName,
    canDownload = role.download,
    koSyncEnabled = features.koReaderSync,
)
