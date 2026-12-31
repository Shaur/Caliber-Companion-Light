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

/** A book file found in the account's downloads directory. */
data class DownloadedBook(val bookId: Int, val format: BookFormat, val file: File)

interface BookFileRepository {
    suspend fun download(book: BookDetails, format: BookFormat): File

    suspend fun downloaded(bookId: Int, format: BookFormat): File?

    /** Every "<id>.<ext>" file of the current account's downloads directory. */
    suspend fun downloaded(): List<DownloadedBook>

    suspend fun deleteDownloaded(bookId: Int, format: BookFormat)
}
