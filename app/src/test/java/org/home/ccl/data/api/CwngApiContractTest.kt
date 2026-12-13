package org.home.ccl.data.api

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class CwngApiContractTest {
    private lateinit var server: MockWebServer
    private lateinit var api: CwngApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val json = Json { ignoreUnknownKeys = true }
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(CwngApi::class.java)
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `login sends csrf header and expected json`() = runBlocking {
        server.enqueue(MockResponse(body = """{"csrf_token":"token-123"}"""))
        server.enqueue(
            MockResponse(
                body = """{
                    "id":1,"name":"test-user","instance_name":"Calibre-Web NextGen",
                    "role":{"download":true},"features":{"koreader_sync":false},
                    "unknown_future_field":"ignored"
                }""",
            ),
        )

        val csrf = api.getCsrf()
        val response = api.login(csrf.csrfToken, LoginRequestDto("test-user", "secret", true))

        assertTrue(response.isSuccessful)
        assertEquals(false, response.body()?.features?.koReaderSync)
        server.takeRequest()
        val login = server.takeRequest()
        assertEquals("/api/v1/auth/login", login.target)
        assertEquals("token-123", login.headers["X-CSRFToken"])
        val body = login.body?.utf8().orEmpty()
        assertTrue(body.contains("\"username\":\"test-user\""))
        assertTrue(body.contains("\"password\":\"secret\""))
        assertTrue(body.contains("\"remember\":true"))
    }

    @Test
    fun `catalog matches deployed cwng envelope`() = runBlocking {
        server.enqueue(
            MockResponse(
                body = """{
                    "items":[{
                        "id":2,"title":"Фундаментальный подход к программной архитектуре",
                        "authors":["Unknown"],"series":null,"series_id":null,
                        "series_index":1.0,"cover_url":"/cover/2/sm?c=123",
                        "formats":["EPUB"],"read_status":"unread","in_progress":false
                    }],
                    "page":1,"per_page":5,"total":1,"sort":"new",
                    "custom_column_definitions":[]
                }""",
            ),
        )

        val result = api.getBooks(1, 5, "new")

        assertEquals(1, result.total)
        assertEquals(2, result.items.single().id)
        assertEquals("EPUB", result.items.single().formats.single())
        assertEquals("/cover/2/sm?c=123", result.items.single().coverUrl)
        assertEquals("/api/v1/books?page=1&per_page=5&sort=new", server.takeRequest().target)
    }

    @Test
    fun `books pass the read status filter as a query parameter`() = runBlocking {
        server.enqueue(
            MockResponse(
                body = """{
                    "items":[],"page":1,"per_page":30,"total":0,"sort":"new",
                    "custom_column_definitions":[]
                }""",
            ),
        )

        val result = api.getBooks(1, 30, "new", search = null, filter = "unread")

        assertEquals(0, result.total)
        assertEquals(
            "/api/v1/books?page=1&per_page=30&sort=new&filter=unread",
            server.takeRequest().target,
        )
    }

    @Test
    fun `details parse formats and nullable description`() = runBlocking {
        server.enqueue(
            MockResponse(
                body = """{
                    "id":2,"uuid":"00000000-0000-0000-0000-000000000002",
                    "title":"Архитектура","authors":[{"id":1,"name":"Unknown"}],
                    "series":null,"rating":null,"cover_url":"/cover/2/md?c=123",
                    "pubdate":null,"description_html":null,"tags":[],
                    "languages":[{"id":"eng","name":"English"}],"publishers":[],
                    "formats":[{
                        "format":"PDF","size_bytes":5242880,
                        "download_url":"/download/2/pdf/book"
                    }],
                    "read_status":"in_progress","in_progress":true,
                    "convert_options":{"sources":["epub"],"targets":["pdf"]}
                }""",
            ),
        )

        val result = api.getBook(2)

        assertEquals("Архитектура", result.title)
        assertEquals("PDF", result.formats.single().format)
        assertEquals(5_242_880L, result.formats.single().sizeBytes)
        assertEquals("/download/2/pdf/book", result.formats.single().downloadUrl)
        assertEquals("/api/v1/books/2", server.takeRequest().target)
    }

    @Test
    fun `read status posts csrf header and status body`() = runBlocking {
        server.enqueue(MockResponse(body = """{"status":"finished"}"""))

        val response = api.setReadStatus(
            bookId = 7,
            csrfToken = "csrf-token-1",
            request = ReadStatusRequestDto("finished"),
        )

        assertTrue(response.isSuccessful)
        assertEquals("finished", response.body()?.status)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/books/7/read-status", request.target)
        assertEquals("csrf-token-1", request.headers["X-CSRFToken"])
        val sent = Json { ignoreUnknownKeys = true }.parseToJsonElement(request.body!!.utf8()).jsonObject
        assertEquals("finished", sent.getValue("status").jsonPrimitive.content)
    }

    @Test
    fun `shelves parse list and paged shelf detail`() = runBlocking {
        server.enqueue(
            MockResponse(
                body = """{
                    "items":[
                        {"id":3,"name":"To read","is_public":false,"is_owner":true,"kobo_sync":true,"count":5},
                        {"id":9,"name":"Favorites","count":0,"is_shaped_future_field":"ignored"}
                    ]
                }""",
            ),
        )
        server.enqueue(
            MockResponse(
                body = """{
                    "id":3,"name":"To read","count":2,
                    "items":[
                        {"id":7,"title":"PDF Book","authors":["A Author"],"series":null,
                         "series_id":null,"series_index":null,"cover_url":"/cover/7",
                         "formats":["PDF"],"read_status":"in_progress","in_progress":true},
                        {"id":10,"title":"EPUB Book","authors":["B Author","C Author"],"series":"Saga",
                         "series_id":4,"series_index":1.0,"cover_url":"/cover/10",
                         "formats":["EPUB"],"read_status":"unread","in_progress":false}
                    ],
                    "page":2,"per_page":30,"total":32,"can_edit":true
                }""",
            ),
        )

        val shelves = api.getShelves()
        assertEquals(2, shelves.items.size)
        assertEquals("To read", shelves.items.first().name)
        assertEquals(5, shelves.items.first().count)

        val shelf = api.getShelf(shelfId = 3, page = 2, perPage = 30, sort = "stored")
        assertEquals(2, shelf.items.size)
        assertEquals("PDF Book", shelf.items.first().title)
        assertEquals(32, shelf.total)
        assertEquals(30, shelf.perPage)

        assertEquals("/api/v1/shelves", server.takeRequest().target)
        assertEquals(
            "/api/v1/shelves/3?page=2&per_page=30&sort=stored",
            server.takeRequest().target,
        )
    }
}
