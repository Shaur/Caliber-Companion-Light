package org.home.ccl.domain.repository

import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.domain.model.CatalogPage
import org.home.ccl.domain.model.Shelf
import java.io.File

interface CatalogRepository {
    suspend fun getBooks(
        page: Int,
        perPage: Int,
        sort: String,
        search: String?,
        readFilter: String?,
    ): CatalogPage

    suspend fun getBook(bookId: Int): BookDetails

    suspend fun getShelves(): List<Shelf>

    suspend fun getShelfBooks(shelfId: Int, page: Int, perPage: Int): CatalogPage

    suspend fun setReadStatus(bookId: Int, status: String)
}

interface BookFileRepository {
    suspend fun download(book: BookDetails, format: BookFormat): File

    suspend fun downloaded(bookId: Int, format: BookFormat): File?

    suspend fun deleteDownloaded(bookId: Int, format: BookFormat)
}
