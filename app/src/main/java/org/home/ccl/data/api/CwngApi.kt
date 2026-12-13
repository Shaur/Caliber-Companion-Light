package org.home.ccl.data.api

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url

interface CwngApi {
    @GET("api/v1/auth/csrf")
    suspend fun getCsrf(): CsrfDto

    @POST("api/v1/auth/login")
    suspend fun login(
        @Header("X-CSRFToken") csrfToken: String,
        @Body request: LoginRequestDto,
    ): Response<UserDto>

    @GET("api/v1/auth/me")
    suspend fun me(): UserDto

    @POST("api/v1/auth/logout")
    suspend fun logout(
        @Header("X-CSRFToken") csrfToken: String,
    ): Response<Unit>

    @GET("api/v1/books")
    suspend fun getBooks(
        @Query("page") page: Int,
        @Query("per_page") perPage: Int,
        @Query("sort") sort: String,
        @Query("search") search: String? = null,
        @Query("filter") filter: String? = null,
        @Query("author") author: Int? = null,
        @Query("series") series: Int? = null,
    ): CatalogResponseDto

    @GET("api/v1/shelves")
    suspend fun getShelves(): ShelvesResponseDto

    @GET("api/v1/shelves/{shelfId}")
    suspend fun getShelf(
        @retrofit2.http.Path("shelfId") shelfId: Int,
        @Query("page") page: Int,
        @Query("per_page") perPage: Int,
        @Query("sort") sort: String,
    ): ShelfDetailDto

    @GET("api/v1/books/{bookId}")
    suspend fun getBook(
        @retrofit2.http.Path("bookId") bookId: Int,
    ): BookDetailsDto

    @POST("api/v1/books/{bookId}/read-status")
    suspend fun setReadStatus(
        @retrofit2.http.Path("bookId") bookId: Int,
        @Header("X-CSRFToken") csrfToken: String,
        @Body request: ReadStatusRequestDto,
    ): Response<ReadStatusResponseDto>

    @Streaming
    @GET
    suspend fun download(@Url url: String): ResponseBody
}
