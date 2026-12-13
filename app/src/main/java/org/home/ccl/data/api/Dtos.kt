package org.home.ccl.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CsrfDto(
    @SerialName("csrf_token") val csrfToken: String = "",
)

@Serializable
data class LoginRequestDto(
    val username: String,
    val password: String,
    val remember: Boolean,
)

@Serializable
data class UserDto(
    val id: Int,
    val name: String,
    @SerialName("instance_name") val instanceName: String = "Calibre-Web NextGen",
    val role: RoleDto = RoleDto(),
    val features: FeaturesDto = FeaturesDto(),
)

@Serializable
data class RoleDto(
    val download: Boolean = false,
)

@Serializable
data class FeaturesDto(
    @SerialName("koreader_sync") val koReaderSync: Boolean = false,
)

@Serializable
data class CatalogResponseDto(
    val items: List<CatalogBookDto> = emptyList(),
    val page: Int = 1,
    @SerialName("per_page") val perPage: Int = 30,
    val total: Int = 0,
)

@Serializable
data class ShelvesResponseDto(
    val items: List<ShelfDto> = emptyList(),
)

@Serializable
data class ShelfDto(
    val id: Int,
    val name: String,
    @SerialName("is_public") val isPublic: Boolean = false,
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("kobo_sync") val koboSync: Boolean = false,
    val count: Int = 0,
)

@Serializable
data class ShelfDetailDto(
    val id: Int,
    val name: String,
    val count: Int = 0,
    val items: List<CatalogBookDto> = emptyList(),
    val page: Int = 1,
    @SerialName("per_page") val perPage: Int = 30,
    val total: Int = 0,
)

@Serializable
data class CatalogBookDto(
    val id: Int,
    val title: String,
    val authors: List<String> = emptyList(),
    val series: String? = null,
    @SerialName("series_id") val seriesId: Int? = null,
    @SerialName("series_index") val seriesIndex: Double? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    val formats: List<String> = emptyList(),
    @SerialName("read_status") val readStatus: String = "unread",
    @SerialName("in_progress") val inProgress: Boolean = false,
)

@Serializable
data class NamedEntityDto(
    val id: Int,
    val name: String,
)

@Serializable
data class LanguageDto(
    val id: String,
    val name: String,
)

@Serializable
data class BookFormatDto(
    val format: String,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    @SerialName("download_url") val downloadUrl: String,
)

@Serializable
data class BookDetailsDto(
    val id: Int,
    val uuid: String? = null,
    val title: String,
    val authors: List<NamedEntityDto> = emptyList(),
    val series: NamedEntityDto? = null,
    @SerialName("series_index") val seriesIndex: Double? = null,
    val rating: Int? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    val pubdate: String? = null,
    @SerialName("description_html") val descriptionHtml: String? = null,
    val tags: List<NamedEntityDto> = emptyList(),
    val languages: List<LanguageDto> = emptyList(),
    val publishers: List<NamedEntityDto> = emptyList(),
    val formats: List<BookFormatDto> = emptyList(),
    @SerialName("read_status") val readStatus: String = "unread",
    @SerialName("in_progress") val inProgress: Boolean = false,
)

@Serializable
data class ReadStatusRequestDto(
    val status: String,
)

@Serializable
data class ReadStatusResponseDto(
    val status: String,
)
