package org.home.ccl.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.home.ccl.domain.model.BookFormat

@Dao
interface ReadingProgressDao {
    @Query(
        """
        SELECT * FROM reading_progress
        WHERE account_key = :accountKey AND book_id = :bookId AND format = :format
        """,
    )
    suspend fun get(
        accountKey: String,
        bookId: Int,
        format: String = BookFormat.PDF.name,
    ): ReadingProgressEntity?

    @Query(
        """
        SELECT * FROM reading_progress
        WHERE account_key = :accountKey AND book_id = :bookId AND format = :format
        """,
    )
    fun observe(
        accountKey: String,
        bookId: Int,
        format: String = BookFormat.PDF.name,
    ): Flow<ReadingProgressEntity?>

    @Upsert
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query(
        """
        UPDATE reading_progress SET pending_sync = 0
        WHERE account_key = :accountKey AND book_id = :bookId AND format = :format
          AND updated_at = :expectedUpdatedAt
        """,
    )
    suspend fun markSyncedIfUnchanged(
        accountKey: String,
        bookId: Int,
        expectedUpdatedAt: Long,
        format: String = BookFormat.PDF.name,
    ): Int

    @Query(
        """
        UPDATE reading_progress SET
          page_index = :pageIndex,
          page_count = :pageCount,
          percentage = :percentage,
          locator = :locator,
          updated_at = :remoteUpdatedAt,
          pending_sync = 0
        WHERE account_key = :accountKey AND book_id = :bookId AND format = :format
          AND updated_at = :expectedUpdatedAt
        """,
    )
    suspend fun applyRemoteIfUnchanged(
        accountKey: String,
        bookId: Int,
        pageIndex: Int,
        pageCount: Int,
        percentage: Double,
        locator: String?,
        remoteUpdatedAt: Long,
        expectedUpdatedAt: Long,
        format: String = BookFormat.PDF.name,
    ): Int
}
