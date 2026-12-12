package org.home.ccl.data.api

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class KoSyncApiContractTest {
    private lateinit var server: MockWebServer
    private lateinit var api: KoSyncApi
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KoSyncApi::class.java)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `auth uses basic authorization and deployed path`() = runBlocking {
        server.enqueue(MockResponse(body = """{"authorized":"OK"}"""))

        val response = api.authorize(Credentials.basic("reader", "secret"))

        assertEquals("OK", response.body()?.authorized)
        val request = server.takeRequest()
        assertEquals("/kosync/users/auth", request.target)
        assertTrue(request.headers["Authorization"]?.startsWith("Basic ") == true)
        assertEquals("application/vnd.koreader.v1+json", request.headers["Accept"])
    }

    @Test
    fun `progress parses locator percentage timestamp and device`() = runBlocking {
        server.enqueue(
            MockResponse(
                body = """{
                    "document":"abc123","progress":"19","percentage":0.34545,
                    "device":"Fold","device_id":"device-1","timestamp":1730000000,
                    "future_field":"ignored"
                }""",
            ),
        )

        val response = api.getProgress("Basic token", "abc123")

        assertEquals("19", response.body()?.progress)
        assertEquals(1_730_000_000L, response.body()?.timestamp)
        assertEquals("device-1", response.body()?.deviceId)
        val request = server.takeRequest()
        val url = "http://localhost${request.target}".toHttpUrl()
        assertEquals(listOf("kosync", "syncs", "progress", "abc123"), url.pathSegments)
        assertEquals("locator,percentage", url.queryParameter("position_kinds"))
        assertEquals("application/vnd.koreader.v1+json", request.headers["Accept"])
    }

    @Test
    fun `update sends one based pdf locator and preserves accepted false`() = runBlocking {
        server.enqueue(MockResponse(body = """{"document":"abc123","timestamp":100,"accepted":false}"""))

        val response = api.putProgress(
            "Basic token",
            KoSyncUpdateRequestDto(
                document = "abc123",
                progress = "19",
                percentage = 19.0 / 55.0,
                device = "CCL Fold",
                deviceId = "device-1",
                timestamp = 100,
            ),
        )

        assertTrue(response.isSuccessful)
        assertFalse(response.body()?.accepted ?: true)
        val request = server.takeRequest()
        val sent = json.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("application/vnd.koreader.v1+json", request.headers["Accept"])
        assertEquals("application/json; charset=utf-8", request.headers["Content-Type"])
        assertEquals("19", sent.getValue("progress").jsonPrimitive.content)
        assertEquals("device-1", sent.getValue("device_id").jsonPrimitive.content)
        assertEquals(100L, sent.getValue("timestamp").jsonPrimitive.long)
        assertEquals(19.0 / 55.0, sent.getValue("percentage").jsonPrimitive.double, 0.000001)
    }
}
