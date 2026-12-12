package org.home.ccl.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingProgressDao {
    @Query("SELECT * FROM reading_progress WHERE account_key = :accountKey AND book_id = :bookId")
    suspend fun get(accountKey: String, bookId: Int): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress WHERE account_key = :accountKey AND book_id = :bookId")
    fun observe(accountKey: String, bookId: Int): Flow<ReadingProgressEntity?>

    @Upsert
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query(
        """
        UPDATE reading_progress SET pending_sync = 0
        WHERE account_key = :accountKey AND book_id = :bookId
          AND updated_at = :expectedUpdatedAt
        """,
    )
    suspend fun markSyncedIfUnchanged(accountKey: String, bookId: Int, expectedUpdatedAt: Long): Int

    @Query(
        """
        UPDATE reading_progress SET
          page_index = :pageIndex,
          page_count = :pageCount,
          percentage = :percentage,
          updated_at = :remoteUpdatedAt,
          pending_sync = 0
        WHERE account_key = :accountKey AND book_id = :bookId
          AND updated_at = :expectedUpdatedAt
        """,
    )
    suspend fun applyRemoteIfUnchanged(
        accountKey: String,
        bookId: Int,
        pageIndex: Int,
        pageCount: Int,
        percentage: Double,
        remoteUpdatedAt: Long,
        expectedUpdatedAt: Long,
    ): Int
}
