package org.home.ccl.data.sync

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.home.ccl.R
import org.home.ccl.core.LocalizedException
import org.home.ccl.data.api.KoSyncApi
import org.home.ccl.data.api.KoSyncProgressDto
import org.home.ccl.data.api.KoSyncUpdateRequestDto
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.data.local.ReadingProgressEntity
import org.home.ccl.data.local.SettingsStore
import org.home.ccl.domain.model.BookFormat
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class KoSyncAuthException(messageRes: Int) : LocalizedException(messageRes)

class KoSyncClient(
    private val sessionManager: SessionManager,
    private val settingsStore: SettingsStore,
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    private val apis = ConcurrentHashMap<String, KoSyncApi>()

    suspend fun authorize() = withKoSync { api, authorization, _ ->
        val response = api.authorize(authorization)
        ensureSuccess(response)
        if (!response.body()?.authorized.equals("OK", ignoreCase = true)) {
            throw KoSyncAuthException(R.string.error_kosync_device_unauthorized)
        }
    }

    suspend fun getProgress(document: String): RemoteReadingProgress? = withKoSync { api, authorization, _ ->
        val response = api.getProgress(authorization, document)
        if (response.code() == 404) return@withKoSync null
        ensureSuccess(response)
        response.body()?.toRemote(document)
    }

    /** Returns true only when CWNG explicitly accepted this revision. */
    suspend fun putProgress(
        progress: ReadingProgressEntity,
        device: String,
    ): Boolean = withKoSync { api, authorization, deviceId ->
        val response = api.putProgress(
            authorization = authorization,
            request = KoSyncUpdateRequestDto(
                document = progress.documentHash,
                progress = progress.progressText(),
                percentage = progress.percentage.coerceIn(0.0, 1.0),
                device = device,
                deviceId = deviceId,
                timestamp = progress.updatedAt,
            ),
        )
        ensureSuccess(response)
        response.body()?.accepted == true
    }

    private suspend fun <T> withKoSync(
        block: suspend (api: KoSyncApi, authorization: String, deviceId: String) -> T,
    ): T = sessionManager.withKoSyncCredentials { serverUrl, username, password ->
        block(apiFor(serverUrl), Credentials.basic(username, password), settingsStore.koSyncDeviceId())
    }

    private fun apiFor(serverUrl: String): KoSyncApi = apis.computeIfAbsent(serverUrl) {
        Retrofit.Builder()
            .baseUrl(serverUrl)
            .client(httpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KoSyncApi::class.java)
    }

    private fun ensureSuccess(response: Response<*>) {
        if (response.isSuccessful) return
        if (response.code() == 401 || response.code() == 403) {
            throw KoSyncAuthException(R.string.error_kosync_auth)
        }
        throw IOException("KOSync HTTP ${response.code()}")
    }
}

private fun ReadingProgressEntity.progressText(): String =
    if (format == BookFormat.EPUB.name) {
        epubProgressText(percentage, locator)
    } else {
        (pageIndex + 1).toString()
    }

private fun KoSyncProgressDto.toRemote(fallbackDocument: String): RemoteReadingProgress? {
    val remoteTimestamp = timestamp ?: return null
    val remotePage = progress?.toIntOrNull()?.takeIf { it > 0 }?.minus(1)
    if (remotePage == null && percentage == null) return null
    return RemoteReadingProgress(
        document = document ?: fallbackDocument,
        pageIndex = remotePage,
        percentage = percentage?.coerceIn(0.0, 1.0),
        timestamp = remoteTimestamp,
        deviceId = deviceId,
        locatorJson = parseEpubProgressText(progress)?.locatorJson,
    )
}
