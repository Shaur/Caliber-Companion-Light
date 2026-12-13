package org.home.ccl.data.local

import org.home.ccl.domain.model.BookFormat

/** Stores Readium locators locally until EPUB KOSync conversion is implemented. */
class EpubProgressRepository(
    private val dao: ReadingProgressDao,
) {
    suspend fun get(accountKey: String, bookId: Int): String? =
        dao.get(accountKey, bookId, BookFormat.EPUB.name)?.locator

    suspend fun save(accountKey: String, bookId: Int, locator: String) {
        val existing = dao.get(accountKey, bookId, BookFormat.EPUB.name)
        val now = System.currentTimeMillis()
        val progress = existing?.copy(
            locator = locator,
            updatedAt = now,
            pendingSync = false,
        ) ?: ReadingProgressEntity(
            accountKey = accountKey,
            bookId = bookId,
            format = BookFormat.EPUB.name,
            documentHash = "",
            pageIndex = 0,
            pageCount = 0,
            percentage = 0.0,
            updatedAt = now,
            pendingSync = false,
            locator = locator,
        )
        dao.upsert(progress)
    }
}
