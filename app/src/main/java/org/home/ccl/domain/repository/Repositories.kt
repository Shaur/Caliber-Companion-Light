package org.home.ccl.domain.repository

import org.home.ccl.domain.model.BookDetails
import org.home.ccl.domain.model.CatalogPage
import java.io.File

interface CatalogRepository {
    suspend fun getBooks(
        page: Int,
        perPage: Int,
        sort: String,
        search: String?,
        discover: Boolean,
    ): CatalogPage

    suspend fun getBook(bookId: Int): BookDetails
}

interface BookFileRepository {
    suspend fun downloadPdf(book: BookDetails): File

    suspend fun downloadedPdf(bookId: Int): File?

    suspend fun deleteDownloadedPdf(bookId: Int)
}
