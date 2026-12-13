package org.home.ccl.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.home.ccl.R
import org.home.ccl.core.LocalizedException
import org.home.ccl.core.network.ServerUrl
import org.home.ccl.data.api.BookDetailsDto
import org.home.ccl.data.api.CatalogBookDto
import org.home.ccl.data.api.LanguageDto
import org.home.ccl.data.api.NamedEntityDto
import org.home.ccl.data.api.ReadStatusRequestDto
import org.home.ccl.data.auth.SessionManager
import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.model.BookFileFormat
import org.home.ccl.domain.model.CatalogBook
import org.home.ccl.domain.model.CatalogPage
import org.home.ccl.domain.model.Language
import org.home.ccl.domain.model.NamedEntity
import org.home.ccl.domain.model.Shelf
import org.home.ccl.domain.repository.CatalogRepository
import org.jsoup.Jsoup

class CatalogRepositoryImpl(
    private val sessionManager: SessionManager,
) : CatalogRepository {
    override suspend fun getShelves(): List<Shelf> =
        sessionManager.withSession { api, _ ->
            api.getShelves().items.map { shelf ->
                Shelf(id = shelf.id, name = shelf.name, bookCount = shelf.count)
            }
        }

    override suspend fun getShelfBooks(shelfId: Int, page: Int, perPage: Int): CatalogPage =
        sessionManager.withSession { api, serverUrl ->
            val shelf = api.getShelf(
                shelfId = shelfId,
                page = page,
                perPage = perPage,
                sort = SHELF_SORT_STORED,
            )
            CatalogPage(
                items = shelf.items.map { it.toDomain(serverUrl) },
                page = shelf.page,
                perPage = shelf.perPage,
                total = shelf.total,
            )
        }

    override suspend fun setReadStatus(bookId: Int, status: String) {
        sessionManager.withSession { api, _ ->
            val csrf = api.getCsrf().csrfToken
            val response = api.setReadStatus(bookId, csrf, ReadStatusRequestDto(status))
            if (!response.isSuccessful) {
                throw LocalizedException(R.string.error_set_read_status)
            }
        }
    }
    override suspend fun getBooks(
        page: Int,
        perPage: Int,
        sort: String,
        search: String?,
        discover: Boolean,
    ): CatalogPage = withContext(Dispatchers.IO) {
        sessionManager.withSession { api, serverUrl ->
            val response = api.getBooks(
                page = page,
                perPage = perPage,
                sort = sort,
                search = search?.takeIf { it.isNotBlank() },
                filter = if (discover) "discover" else null,
            )
            CatalogPage(
                items = response.items.map { it.toDomain(serverUrl) },
                page = response.page,
                perPage = response.perPage,
                total = response.total,
            )
        }
    }

    override suspend fun getBook(bookId: Int): BookDetails = withContext(Dispatchers.IO) {
        sessionManager.withSession { api, serverUrl ->
            api.getBook(bookId).toDomain(serverUrl)
        }
    }
}

private fun CatalogBookDto.toDomain(serverUrl: String) = CatalogBook(
    id = id,
    title = title,
    authors = authors,
    series = series,
    seriesId = seriesId,
    seriesIndex = seriesIndex,
    coverUrl = coverUrl?.let { ServerUrl.resolve(serverUrl, it) },
    formats = formats,
    readStatus = readStatus,
    inProgress = inProgress,
)

private fun BookDetailsDto.toDomain(serverUrl: String) = BookDetails(
    id = id,
    uuid = uuid,
    title = title,
    authors = authors.map { it.toDomain() },
    series = series?.toDomain(),
    seriesIndex = seriesIndex,
    rating = rating,
    coverUrl = coverUrl?.let { ServerUrl.resolve(serverUrl, it) },
    publicationDate = pubdate,
    description = descriptionHtml
        ?.takeIf { it.isNotBlank() }
        ?.let { Jsoup.parse(it).text().takeIf(String::isNotBlank) },
    tags = tags.map { it.toDomain() },
    languages = languages.map { it.toDomain() },
    publishers = publishers.map { it.toDomain() },
    formats = formats.map {
        BookFileFormat(
            format = it.format,
            sizeBytes = it.sizeBytes,
            downloadUrl = it.downloadUrl,
        )
    },
    readStatus = readStatus,
    inProgress = inProgress,
)

private fun NamedEntityDto.toDomain() = NamedEntity(id = id, name = name)

private fun LanguageDto.toDomain() = Language(code = id, name = name)

private const val SHELF_SORT_STORED = "stored"
