package org.home.ccl.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface KoSyncApi {
    @GET("kosync/users/auth")
    @Headers("Accept: application/vnd.koreader.v1+json")
    suspend fun authorize(
        @Header("Authorization") authorization: String,
    ): Response<KoSyncAuthDto>

    @GET("kosync/syncs/progress/{document}")
    @Headers("Accept: application/vnd.koreader.v1+json")
    suspend fun getProgress(
        @Header("Authorization") authorization: String,
        @Path("document") document: String,
        @Query("position_kinds") positionKinds: String = "locator,percentage",
    ): Response<KoSyncProgressDto>

    @PUT("kosync/syncs/progress")
    @Headers("Accept: application/vnd.koreader.v1+json")
    suspend fun putProgress(
        @Header("Authorization") authorization: String,
        @Body request: KoSyncUpdateRequestDto,
    ): Response<KoSyncUpdateResponseDto>
}

@Serializable
data class KoSyncAuthDto(
    val authorized: String? = null,
)

@Serializable
data class KoSyncProgressDto(
    val document: String? = null,
    val progress: String? = null,
    val percentage: Double? = null,
    val device: String? = null,
    @SerialName("device_id")
    val deviceId: String? = null,
    val timestamp: Long? = null,
)

@Serializable
data class KoSyncUpdateRequestDto(
    val document: String,
    val progress: String,
    val percentage: Double,
    val device: String,
    @SerialName("device_id")
    val deviceId: String,
    val timestamp: Long,
)

@Serializable
data class KoSyncUpdateResponseDto(
    val document: String? = null,
    val timestamp: Long? = null,
    val accepted: Boolean? = null,
)
